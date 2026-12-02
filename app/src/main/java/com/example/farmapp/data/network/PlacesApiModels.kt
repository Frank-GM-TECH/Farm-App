package com.example.farmapp.data.network

import kotlinx.serialization.Serializable

@Serializable
data class PlacesAutocompleteRequest(
    val input: String,
    val includedRegionCodes: List<String> = listOf("PE")
)

@Serializable
data class PlacesAutocompleteResponse(
    val suggestions: List<Suggestion>? = null
)

@Serializable
data class Suggestion(
    val placePrediction: PlacePrediction? = null
)

@Serializable
data class PlacePrediction(
    val placeId: String,
    val text: PlaceText
)

@Serializable
data class PlaceText(
    val text: String
)

@Serializable
data class PlaceDetailsResponse(
    val id: String? = null,
    val formattedAddress: String? = null,
    val location: PlaceLocation? = null,
    val displayName: DisplayName? = null
)

@Serializable
data class DisplayName(
    val text: String
)

@Serializable
data class PlaceLocation(
    val latitude: Double,
    val longitude: Double
)
