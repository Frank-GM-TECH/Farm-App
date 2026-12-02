package com.example.farmapp.data.network

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Interface Retrofit para la "Caja Negra" de Google Maps Platform (Routes API).
 */
interface RoutesApiService {

    @POST("directions/v2:computeRoutes")
    suspend fun computeRoute(
        @Body request: RoutesComputeRequest,
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = "routes.duration,routes.distanceMeters"
    ): RoutesComputeResponse

    companion object {
        const val BASE_URL = "https://routes.googleapis.com/"
    }
}
