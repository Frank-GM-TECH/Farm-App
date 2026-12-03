package com.example.farmapp.ui.checkout

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.example.farmapp.BuildConfig
import com.example.farmapp.data.address.AddressDao
import com.example.farmapp.data.address.AddressEntity
import com.example.farmapp.data.network.PlacesApiService
import com.example.farmapp.data.network.PlacesAutocompleteRequest
import com.example.farmapp.data.network.Suggestion
import retrofit2.HttpException

data class MockLocation(
    val alias: String,
    val street: String,
    val lat: Double,
    val lng: Double,
    val icon: ImageVector
)

val MOCK_LOCATIONS = listOf(
    MockLocation("Mi Casa", "Av. Javier Prado Este 1234, San Isidro", -12.091004, -77.018251, Icons.Filled.Home),
    MockLocation("Trabajo", "Calle Las Begonias 450, San Isidro", -12.096307, -77.025345, Icons.Filled.Work),
    MockLocation("Casa Abuela", "Av. Arequipa 3420, San Isidro", -12.103099, -77.032608, Icons.Filled.LocationOn)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmAppDeliveryAddressScreen(
    addressDao: AddressDao,
    placesApi: PlacesApiService,
    mapSelectedAddress: String? = null,
    mapSelectedLatitude: Double? = null,
    mapSelectedLongitude: Double? = null,
    onBack: () -> Unit,
    onOpenMapPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    var reference by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable(mapSelectedAddress) { mutableStateOf(mapSelectedAddress ?: "") }
    // Las coordenadas solo son válidas si vienen del mapa o de Place Details.
    // Una dirección tecleada libremente nunca recibe coordenadas inventadas.
    var selectedLatitude by rememberSaveable(mapSelectedAddress, mapSelectedLatitude, mapSelectedLongitude) {
        mutableStateOf(mapSelectedLatitude)
    }
    var selectedLongitude by rememberSaveable(mapSelectedAddress, mapSelectedLatitude, mapSelectedLongitude) {
        mutableStateOf(mapSelectedLongitude)
    }
    var locationError by remember { mutableStateOf(false) }
    var predictions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    var isFetchingPlace by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    // Efecto para buscar predicciones a la nueva API REST directamente
    LaunchedEffect(searchQuery, selectedLatitude, selectedLongitude) {
        // Ya se seleccionó una dirección verificada por mapa o Place Details.
        // No volver a abrir las sugerencias por el mismo texto.
        if (selectedLatitude != null && selectedLongitude != null) {
            predictions = emptyList()
            return@LaunchedEffect
        }
        if (searchQuery.length < 3) {
            predictions = emptyList()
            return@LaunchedEffect
        }
        delay(300) // Debounce
        try {
            val request = PlacesAutocompleteRequest(input = searchQuery)
            Log.d("FarmAppPlaces", "Consultando API REST con input: $searchQuery")
            
            val response = placesApi.getAutocomplete(request, BuildConfig.MAPS_API_KEY)
            predictions = response.suggestions?.take(7) ?: emptyList()
            Log.d("FarmAppPlaces", "Google Places devolvió ${predictions.size} resultados para '$searchQuery'")
        } catch (e: HttpException) {
            Log.e("FarmAppPlaces", "HTTP Error ${e.code()}: ${e.response()?.errorBody()?.string()}", e)
            predictions = emptyList()
        } catch (e: Exception) {
            Log.e("FarmAppPlaces", "Error REST Places API general: ${e.message}", e)
            predictions = emptyList()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Mis Direcciones") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Volver") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "¿A dónde enviamos tu pedido?",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Búsqueda interactiva de direcciones (A donde)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    selectedLatitude = null
                    selectedLongitude = null
                    locationError = false
                },
                placeholder = { Text("A dónde") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { 
                    IconButton(onClick = onOpenMapPicker) {
                        Icon(Icons.Default.Map, contentDescription = "Abrir Mapa", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            
            // Sugerencias de Autocompletado de Google API REST
            if (predictions.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    LazyColumn {
                        items(predictions) { suggestion ->
                            val prediction = suggestion.placePrediction
                            val text = prediction?.text?.text ?: return@items
                            
                            ListItem(
                                headlineContent = { Text(text) },
                                modifier = Modifier.clickable {
                                    if (isFetchingPlace) return@clickable
                                    isFetchingPlace = true
                                    scope.launch {
                                        try {
                                            val placeId = prediction.placeId
                                            val details = placesApi.getPlaceDetails(placeId, BuildConfig.MAPS_API_KEY)
                                            val latLng = details.location
                                            
                                            if (latLng != null) {
                                                // Guardar juntos el texto Y las coordenadas reales del lugar.
                                                searchQuery = details.formattedAddress ?: text
                                                selectedLatitude = latLng.latitude
                                                selectedLongitude = latLng.longitude
                                                locationError = false
                                                predictions = emptyList()
                                            } else {
                                                locationError = true
                                            }
                                        } catch (e: Exception) {
                                            Log.e("FarmAppPlaces", "Error de geocodificación REST", e)
                                        } finally {
                                            isFetchingPlace = false
                                        }
                                    }
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
            
            Text(
                "Direcciones Guardadas", 
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Lista de Direcciones Guardadas
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f) // Ocupa todo el espacio restante disponible en medio
            ) {
                items(MOCK_LOCATIONS) { mockLocation ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    val newAddress = AddressEntity(
                                        alias = mockLocation.alias,
                                        streetAddress = mockLocation.street,
                                        referenceNotes = reference.takeIf { it.isNotBlank() },
                                        latitude = mockLocation.lat,
                                        longitude = mockLocation.lng,
                                        isDefault = true
                                    )
                                    addressDao.clearOtherDefaults(-1)
                                    addressDao.insertAddress(newAddress)
                                    onBack()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(imageVector = mockLocation.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(text = mockLocation.alias, style = MaterialTheme.typography.titleMedium)
                                Text(text = mockLocation.street, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Removido el Spacer(weight = 1f) que generaba el espacio oscuro/pared en pantallas pequeñas
            Spacer(modifier = Modifier.height(8.dp))

            if (locationError) {
                Text(
                    "Selecciona una sugerencia válida o marca el punto en el mapa antes de guardar.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = {
                    val lat = selectedLatitude
                    val lng = selectedLongitude
                    val validCoordinates = lat != null && lng != null &&
                        lat.isFinite() && lng.isFinite() &&
                        lat in -90.0..90.0 && lng in -180.0..180.0
                    if (searchQuery.isBlank() || !validCoordinates) {
                        locationError = true
                        return@Button
                    }
                    scope.launch {
                        val newAddress = AddressEntity(
                            alias = "Nueva Búsqueda",
                            streetAddress = searchQuery.trim(),
                            referenceNotes = reference.takeIf { it.isNotBlank() },
                            latitude = lat!!,
                            longitude = lng!!,
                            isDefault = true
                        )
                        addressDao.clearOtherDefaults(-1)
                        addressDao.insertAddress(newAddress)
                        onBack()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp, top = 8.dp)
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text(
                    "Confirmar Dirección",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
