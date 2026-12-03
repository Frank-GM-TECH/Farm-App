package com.example.farmapp.data.logistics

import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

/**
 * La ruta y su costo se cotizan en Cloud Functions.
 * Android NO recibe la clave privada de Routes API ni decide el importe final.
 * El SDK Callable envía el contexto Firebase Auth/App Check de la sesión.
 */
class FirebaseLogisticsRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("us-central1")
) : LogisticsRepository {

    override suspend fun getDeliveryEstimate(
        destinationLat: Double,
        destinationLng: Double
    ): Result<DeliveryEstimate> = runCatching {
        require(destinationLat.isFinite() && destinationLat in -90.0..90.0)
        require(destinationLng.isFinite() && destinationLng in -180.0..180.0)

        val response = functions.getHttpsCallable("quoteDelivery")
            .call(mapOf("latitude" to destinationLat, "longitude" to destinationLng))
            .await()
        val quote = response.data as? Map<*, *>
            ?: error("Respuesta de cotización inválida.")
        val quoteId = (quote["quoteId"] as? String)?.takeIf { it.isNotBlank() }
            ?: error("La cotización no tiene identificador.")
        val distanceKm = (quote["distanceKm"] as? Number)?.toDouble()
            ?: error("La cotización no incluye distancia.")
        val estimatedMinutes = (quote["estimatedMinutes"] as? Number)?.toInt()
            ?: error("La cotización no incluye ETA.")
        val deliveryFeeCents = (quote["deliveryFeeCents"] as? Number)?.toLong()
            ?: error("La cotización no incluye el costo.")

        check(distanceKm.isFinite() && distanceKm >= 0.0 &&
            estimatedMinutes >= 0 && deliveryFeeCents >= 500)
        DeliveryEstimate(
            distanceKm = distanceKm,
            estimatedMinutes = estimatedMinutes,
            deliveryCost = deliveryFeeCents / 100.0,
            quoteId = quoteId
        )
    }
}
