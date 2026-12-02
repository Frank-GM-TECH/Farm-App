package com.example.farmapp.data.network

import kotlinx.serialization.Serializable

// ==========================================
// REQUEST MODELS (Lo que enviamos a Google)
// ==========================================

@Serializable
data class RoutesComputeRequest(
    val origin: Waypoint,
    val destination: Waypoint,
    val travelMode: String = "TWO_WHEELER", // Motocicleta/Delivery
    val routingPreference: String = "TRAFFIC_AWARE" // IA predictiva activada
)

@Serializable
data class Waypoint(
    val location: Location
)

@Serializable
data class Location(
    val latLng: LatLng
)

@Serializable
data class LatLng(
    val latitude: Double,
    val longitude: Double
)

// ==========================================
// RESPONSE MODELS (Lo que responde Google)
// ==========================================

@Serializable
data class RoutesComputeResponse(
    val routes: List<Route> = emptyList()
)

@Serializable
data class Route(
    val distanceMeters: Int,
    val duration: String // Ej: "1200s"
)
