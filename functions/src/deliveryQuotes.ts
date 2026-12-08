import {onCall, HttpsError} from "firebase-functions/v2/https";
import * as logger from "firebase-functions/logger";
import {defineSecret} from "firebase-functions/params";
import {getFirestore, Timestamp} from "firebase-admin/firestore";

/**
 * La clave de Routes API solo existe en Secret Manager / Cloud Functions.
 * NO debe enviarse a Android: ese cliente no puede proteger secretos REST.
 */
export const googleRoutesApiKey = defineSecret("GOOGLE_ROUTES_API_KEY");

const ORIGIN = {latitude: -12.121516, longitude: -77.029851}; // Demo: Miraflores
const QUOTE_VALIDITY_MS = 15 * 60 * 1000;

function isCoordinate(value: unknown, min: number, max: number): value is number {
  return typeof value === "number" && Number.isFinite(value) &&
    value >= min && value <= max;
}

/** Cotización firmada implícitamente por su ubicación en Firestore del UID. */
export const quoteDelivery = onCall(
  {
    region: "us-central1",
    enforceAppCheck: process.env.FUNCTIONS_EMULATOR !== "true",
    secrets: [googleRoutesApiKey],
  },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Inicia sesión para calcular el delivery.");

    const input = request.data as {latitude?: unknown; longitude?: unknown} | null;
    const latitude = input?.latitude;
    const longitude = input?.longitude;
    if (!isCoordinate(latitude, -90, 90) ||
        !isCoordinate(longitude, -180, 180)) {
      throw new HttpsError("invalid-argument", "Coordenadas inválidas.");
    }

    const key = googleRoutesApiKey.value();
    if (!key) {
      logger.error("delivery.secret_missing");
      throw new HttpsError("failed-precondition", "Routes API no está configurada.");
    }

    // El usuario no elige el origen ni el precio; ambos son controlados por backend.
    const routeRequest = {
      origin: {location: {latLng: ORIGIN}},
      destination: {location: {latLng: {latitude, longitude}}},
      travelMode: "TWO_WHEELER",
      routingPreference: "TRAFFIC_AWARE",
    };

    let route: {distanceMeters?: number; duration?: string} | undefined;
    try {
      const response = await fetch("https://routes.googleapis.com/directions/v2:computeRoutes", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Goog-Api-Key": key,
          "X-Goog-FieldMask": "routes.distanceMeters,routes.duration",
        },
        body: JSON.stringify(routeRequest),
        signal: AbortSignal.timeout(12000),
      });
      if (!response.ok) {
        // Registrar únicamente códigos de diagnóstico, nunca clave, dirección ni cuerpo completo.
        const payload = await response.json().catch(() => null) as {
          error?: {status?: string; details?: Array<{reason?: string}>};
        } | null;
        const safeCode = (value: unknown) => typeof value === "string" &&
          /^[A-Z][A-Z0-9_]{0,100}$/.test(value) ? value : undefined;
        logger.error("delivery.routes_http_error", {
          httpStatus: response.status,
          apiStatus: safeCode(payload?.error?.status),
          reasons: payload?.error?.details?.map(detail => safeCode(detail.reason)).filter(Boolean) ?? [],
        });
        throw new HttpsError("unavailable", "No se pudo calcular la ruta. Vuelve a intentarlo.");
      }
      const result = await response.json() as {
        routes?: Array<{distanceMeters?: number; duration?: string}>;
      };
      route = result.routes?.[0];
    } catch (error) {
      if (error instanceof HttpsError) throw error;
      logger.error("delivery.routes_request_failed", {
        kind: error instanceof Error ? error.name : "Unknown",
      });
      throw new HttpsError("unavailable", "No se pudo calcular la ruta. Vuelve a intentarlo.");
    }

    const distanceMeters = route?.distanceMeters;
    const durationSeconds = Number(route?.duration?.replace(/s$/, ""));
    if (typeof distanceMeters !== "number" || !Number.isSafeInteger(distanceMeters) ||
        distanceMeters < 0 || distanceMeters > 150000 ||
        !Number.isFinite(durationSeconds) || durationSeconds < 0) {
      logger.warn("delivery.invalid_route", {
        routePresent: Boolean(route),
        distancePresent: typeof distanceMeters === "number",
        durationValid: Number.isFinite(durationSeconds),
      });
      throw new HttpsError("failed-precondition", "La ruta devuelta no es válida.");
    }

    // S/ 3 de base + S/ 1.50/km, mínimo S/ 5. Cálculo entero en céntimos.
    const deliveryFeeCents = Math.max(500, 300 + Math.round(distanceMeters * 150 / 1000));
    const estimatedMinutes = Math.ceil(durationSeconds / 60);
    const now = Date.now();
    // Colección exclusivamente del servidor; las reglas Firestore del
    // cliente deben prohibir cualquier escritura/lectura de estas cotizaciones.
    const quoteRef = getFirestore().collection("serverDeliveryQuotes").doc();
    try {
      await quoteRef.set({
      userId: uid,
      latitude, longitude, distanceMeters, estimatedMinutes, deliveryFeeCents,
      createdAt: Timestamp.fromMillis(now),
      expiresAtMillis: now + QUOTE_VALIDITY_MS,
      });
    } catch (error) {
      logger.error("delivery.quote_write_failed", {
        kind: error instanceof Error ? error.name : "Unknown",
      });
      throw new HttpsError("internal", "No se pudo guardar la cotización.");
    }
    logger.info("delivery.quote_created");

    return {
      quoteId: quoteRef.id,
      distanceKm: distanceMeters / 1000,
      estimatedMinutes,
      deliveryFeeCents,
    };
  }
);
