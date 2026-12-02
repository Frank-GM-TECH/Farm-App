package com.example.farmapp.ui.checkout

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import kotlinx.coroutines.launch
import com.example.farmapp.data.address.AddressDao
import com.example.farmapp.data.address.AddressEntity
import android.location.Geocoder
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmAppMapPickerScreen(
    onLocationSelected: (String, Double, Double) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // Coordenadas iniciales (Centro de San Isidro por defecto)
    val initialPosition = LatLng(-12.0970, -77.0270)
    
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialPosition, 16f)
    }

    var isGeocoding by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Ubica tu dirección") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Volver") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                )
            )
        },
        bottomBar = {
            Surface(
                shadowElevation = 16.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Mueve el mapa para ajustar la ubicación",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (isGeocoding) return@Button
                            val target = cameraPositionState.position.target
                            isGeocoding = true
                            
                            scope.launch {
                                // Obtenemos el nombre de la calle (Geocodificación Inversa)
                                val addressName = withContext(Dispatchers.IO) {
                                    try {
                                        val geocoder = Geocoder(context, Locale.getDefault())
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            var finalAddress = "Ubicación en el Mapa"
                                            val latch = CountDownLatch(1)
                                            geocoder.getFromLocation(target.latitude, target.longitude, 1) { results ->
                                                if (results.isNotEmpty()) {
                                                    finalAddress = results[0].thoroughfare ?: results[0].getAddressLine(0) ?: "Dirección Desconocida"
                                                }
                                                latch.countDown()
                                            }
                                            latch.await(2, TimeUnit.SECONDS)
                                            finalAddress
                                        } else {
                                            @Suppress("DEPRECATION")
                                            val results = geocoder.getFromLocation(target.latitude, target.longitude, 1)
                                            if (!results.isNullOrEmpty()) {
                                                results[0].thoroughfare ?: results[0].getAddressLine(0) ?: "Dirección Desconocida"
                                            } else {
                                                "Ubicación en el Mapa"
                                            }
                                        }
                                    } catch (e: Exception) {
                                        "Ubicación Seleccionada"
                                    }
                                }
                                
                                // Ejecutar Callback pasando la dirección seleccionada
                                onLocationSelected(addressName, target.latitude, target.longitude)
                                isGeocoding = false
                                onBack() // Cerrar el mapa
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isGeocoding
                    ) {
                        if (isGeocoding) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text("Confirmar esta ubicación")
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                uiSettings = MapUiSettings(zoomControlsEnabled = false)
            )
            
            // Icono central fijo (Pin flotante)
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = "Pin de ubicación",
                tint = Color.Red,
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center)
                    .offset(y = (-24).dp) // Elevar para que la punta apunte al centro exacto
            )
        }
    }
}
