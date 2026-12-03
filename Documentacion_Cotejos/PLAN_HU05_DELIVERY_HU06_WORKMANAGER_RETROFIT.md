# FarmApp — Plan por etapas: HU05 delivery, HU06 WorkManager y Retrofit

**Fecha de revisión:** 03/12/2026  
**Rama:** `main` (cambios aún no desplegados en Firebase ni Play Store).
**Fuente de los criterios:** Excel `Planificacion_FARM_APP_Estilo_Modelo`,
hoja PLANIFICACION, celdas **E22** (API externa por Retrofit),
**E24-E26** (GPS, Maps y sincronización en tiempo real), y
**E27-E28** (WorkManager y notificaciones locales).

## Etapa 1 — Corregir delivery antes de otra versión

### Cambios preparados en GitHub

1. El mapa devuelve dirección, latitud y longitud por `SavedStateHandle`;
   `FarmAppDeliveryAddressScreen` guarda coordenadas reales de Map Picker
   o Place Details. No se inventa `(-12.0970,-77.0270)` para una búsqueda manual.
2. Las direcciones anteriores con el alias `Nueva Búsqueda` y las antiguas
   coordenadas de relleno requieren selección nueva para cotizar.
3. `quoteDelivery` en Cloud Functions consulta Routes API con
   **`GOOGLE_ROUTES_API_KEY` en Secret Manager**, registra una cotización
   con caducidad de 15 minutos y devuelve `quoteId`, ETA y tarifa.
4. La aplicación pide esa cotización a Cloud Functions, no a Routes REST
   directamente. No puede modificar el importe para el pedido, solo enviar
   el identificador de cotización.
5. `createOrder` valida en una transacción de Firestore que la cotización
   existe, no ha caducado y pertenece al UID. **El servidor** suma la tarifa
   al total, guarda `deliveryFeeCents` y las coordenadas cotizadas.
6. `FarmOrder.isStructurallyValid()` y el dashboard de pedidos reconocen
   el costo del envío. Hay prueba unitaria para la aritmética del pedido.
7. Se quitó la clave literal de `app/build.gradle.kts`. Gradle ahora lee
   `MAPS_API_KEY` de `local.properties` (ignorado por Git) o del entorno.

### Requisitos de seguridad y despliegue obligatorios

**NO distribuir una AAB nueva hasta completar la secuencia.**

- La clave antigua estuvo comprometida en el historial Git y potencialmente
  en versiones compiladas. Retirarla de `HEAD` no basta: revisar uso,
  cuotas, restricciones y **rotarla en Google Cloud**. Nunca enviar una
  clave ni un keystore por chat o en commits.
- Se necesitan **dos credenciales separadas**:
  - `MAPS_API_KEY`: clave restringida al SDK Android para mostrar el mapa;
    configurar bajo `local.properties` sin subirla al repositorio
    (`MAPS_API_KEY=VALOR_RESTRINGIDO`).
  - `GOOGLE_ROUTES_API_KEY`: secret de Cloud Functions con permiso exclusivo
    para la Routes API; no se incorpora a Android.
- En el equipo del desarrollador y proyecto correcto:
  ```powershell
  firebase functions:secrets:set GOOGLE_ROUTES_API_KEY --project farm-app-c5291
  npm --prefix functions run build
  .\gradlew.bat :app:testNormalDebugUnitTest --tests "com.example.farmapp.dashboard.DashboardMetricsTest"
  .\gradlew.bat :app:assemblePlayStoreDebug
  ```
  Solo tras revisar los resultados y las reglas de Firestore, desplegar
  **primero** `quoteDelivery` y luego `createOrder` a `farm-app-c5291`:
  ```powershell
  firebase deploy --project farm-app-c5291 --only functions:quoteDelivery
  firebase deploy --project farm-app-c5291 --only functions:createOrder
  ```
- **Auditar las reglas de Firestore que están publicadas en Firebase Console**:
  no hay `firestore.rules` administrado desde este repositorio.
  La colección `serverDeliveryQuotes` debe ser inaccesible para clientes,
  incluso al UID propietario; solo el Admin SDK de Cloud Functions debe
  poder crear o leer una cotización. Revisar reglas comodín permisivas, ya que
  un `allow` en otra coincidencia puede conceder acceso.
- **Compatibilidad temporal:** pedidos de versiones antiguas sin `quoteId`
  siguen usando el importe anterior sin tarifa de envío. Se conserva para no
  romper la versión 0.2.0 ya instalada. **No usar esto para pagos reales**:
  la omisión voluntaria de un `quoteId` evitaría cobrar delivery. Eliminar
  el camino legado cuando la distribución obligatoria de la nueva versión
  esté completada.
- **Places API REST aún se llama desde Android con `MAPS_API_KEY`**.
  Esto NO se convierte en una credencial privada por moverla a
  `local.properties`: el valor termina en la APK/AAB. Antes de pasar a
  producción, migrar Places al SDK Android con restricciones por paquete/SHA
  o pasar las llamadas REST por un backend protegido y con límites.
- El punto de origen logístico actual es fijo, en Miraflores, como demostración.
  No es una botica seleccionada dinámicamente ni un repartidor en marcha.
- Si la nueva Cloud Function no está desplegada o faltan secretos, la
  cotización fallará y no se permitirá confirmar delivery, por diseño.

### Pruebas manuales necesarias

1. Elegir un lugar desde **Google Places** y confirmar: guardar su lat/lng.
2. Repetir eligiendo un punto en **Google Maps**. Comprobar que no recibe
   las coordenadas de relleno, sino las coordenadas elegidas.
3. Escribir solo texto libre sin seleccionar lugar: debe pedir selección
   válida, sin crear dirección con coordenadas ficticias.
4. Crear un pedido demo con delivery y comparar **total en Android** con
   **total en `users/{uid}/orders`**; el servidor debe registrar
   `deliveryFeeCents` y suma exacta.
5. Cambiar de DELIVERY a PICKUP mientras hay cotización pendiente:
   el costo anterior no debe incorporarse al pedido.
6. Intentar usar cotización vencida o de otro UID: rechazar pedido.
7. Repetir pedido con el mismo `requestId`: idempotencia sin doble
   descuento de stock ni doble cargo.
8. Probar que el dashboard Mis pedidos incluye las compras con delivery.

## Etapa 2 — HU06 WorkManager

Ya existen `PrepareInventoryReportWorker` y `SaveInventoryReportWorker`,
pero son informes manuales de demostración, **no** alertas de inventario.

Implementar:
- Modelo de vencimiento por **lote** (no solo por producto); definir cómo se
  ingresa y actualiza el vencimiento en Firestore/Room.
- `PeriodicWorkRequest` único para verificar bajo stock y lotes próximos
  a vencer, con límites y reintentos controlados.
- Notificaciones locales para el administrador y solicitud de permiso
  `POST_NOTIFICATIONS` en Android 13+; evitar alertas duplicadas.
- Pantalla observable para ver el último resultado, cantidad de alertas
  y estado de WorkManager.
- Pruebas unitarias, instrumentadas y de dispositivo. WorkManager es
  **aproximado**, no una alarma exacta.

## Etapa 3 — Retrofit funcional (E22 sin DNI obligatorio)

**Usar Google Places, que ya es visible en la pantalla de direcciones**,
como evidencia de `Retrofit` consumiendo API REST. Mostrar petición,
respuesta JSON convertida a modelos y autocompletado en Android.

Para completarlo como criterio evaluable: mensajes claros de carga/error,
prueba con ubicaciones reales y documentación del recorrido
Pantalla → PlacesApiService → Retrofit → modelos → UI.
La seguridad de las llamadas REST (señalada arriba) es condición de
publicación.

No es necesario añadir una consulta privada a RENIEC si la profesora
acepta cualquier API REST funcional.

## Etapa 4 — HU05 rastreo GPS real (si es exigido)

El mapa del cliente y la predicción de ETA **no** demuestran rastreo de
repartidor en tiempo real. Haría falta un rol de repartidor, permisos
de ubicación y actualizaciones de posición autenticadas y autorizadas,
con escucha del cliente, política de privacidad y ciclo de vida de
seguimiento. No inventar posiciones ni cargar una ruta simulada como
prueba de rastreo real.

## Estado de verificación

**GitHub contiene los cambios de la etapa 1.** No está confirmada una
compilación de Android, una compilación TypeScript, despliegue de
Cloud Functions, rotación de claves, publicación de AAB ni prueba en móvil.
Las etapas 2–4 están planificadas, no implementadas en este documento.

Referencias:
- https://developers.google.com/maps/api-security-best-practices
- https://firebase.google.com/docs/functions/config-env
- https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work
