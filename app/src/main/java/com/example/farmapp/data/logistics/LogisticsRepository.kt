package com.example.farmapp.data.logistics

import android.util.Log
import com.example.farmapp.data.network.LatLng
import com.example.farmapp.data.network.Location
import com.example.farmapp.data.network.RoutesApiService
import com.example.farmapp.data.network.RoutesComputeRequest
import com.example.farmapp.data.network.Waypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Modelo de Dominio de FarmApp.
 * Representa la estimación final limpia para mostrar al usuario.
 */
data class DeliveryEstimate(
    val distanceKm: Double,
    val estimatedMinutes: Int,
    val deliveryCost: Double,
    val quoteId: String? = null
)

interface LogisticsRepository {
    suspend fun getDeliveryEstimate(
        destinationLat: Double,
        destinationLng: Double
    ): Result<DeliveryEstimate>
}

/**
 * Implementación Real que consulta a la API de Google y aplica las reglas de cobro.
 */
class NetworkLogisticsRepository(
    private val routesApi: RoutesApiService,
    private val apiKey: String // Se inyectará desde BuildConfig o res/values
) : LogisticsRepository {

    // Mock de la Farmacia Central (Punto de Partida para el MVP)
    // Coordenadas de ejemplo: Parque Kennedy, Miraflores.
    private val pharmacyLocation = LatLng(-12.121516, -77.029851)

    override suspend fun getDeliveryEstimate(
        destinationLat: Double,
        destinationLng: Double
    ): Result<DeliveryEstimate> = withContext(Dispatchers.IO) {
        try {
            val request = RoutesComputeRequest(
                origin = Waypoint(Location(pharmacyLocation)),
                destination = Waypoint(Location(LatLng(destinationLat, destinationLng)))
            )

            // Consumimos la "Caja Negra" de IA predictiva de Google
            val response = routesApi.computeRoute(request, apiKey)
            val route = response.routes.firstOrNull() 
                ?: throw Exception("No se encontró una ruta posible")

            // Parsear resultados
            val distanceKm = route.distanceMeters / 1000.0
            
            // Google devuelve el tiempo así: "1200s"
            val durationSeconds = route.duration.removeSuffix("s").toIntOrNull() ?: 0
            val estimatedMinutes = durationSeconds / 60

            // ----------------------------------------------------
            // REGLAS DE NEGOCIO: CÁLCULO DEL COSTO DE DELIVERY
            // ----------------------------------------------------
            val baseFare = 3.0 // Tarifa base S/ 3.00
            val pricePerKm = 1.5 // S/ 1.50 por cada Km

            var totalCost = baseFare + (distanceKm * pricePerKm)
            
            // Si la distancia es muy corta, cobramos mínimo S/ 5.00
            if (totalCost < 5.0) totalCost = 5.0

            Result.success(
                DeliveryEstimate(
                    distanceKm = distanceKm,
                    estimatedMinutes = estimatedMinutes,
                    deliveryCost = totalCost
                )
            )

        } catch (e: Exception) {
            Log.e("LogisticsRepo", "Error al calcular logística con IA", e)
            Result.failure(e)
        }
    }
}
