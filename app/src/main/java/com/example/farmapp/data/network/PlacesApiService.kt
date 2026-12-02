package com.example.farmapp.data.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

interface PlacesApiService {

    @POST("v1/places:autocomplete")
    suspend fun getAutocomplete(
        @Body request: PlacesAutocompleteRequest,
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = "suggestions.placePrediction.placeId,suggestions.placePrediction.text.text"
    ): PlacesAutocompleteResponse

    @GET("v1/places/{placeId}")
    suspend fun getPlaceDetails(
        @Path("placeId") placeId: String,
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = "id,displayName.text,formattedAddress,location"
    ): PlaceDetailsResponse

    companion object {
        const val BASE_URL = "https://places.googleapis.com/"
    }
}
