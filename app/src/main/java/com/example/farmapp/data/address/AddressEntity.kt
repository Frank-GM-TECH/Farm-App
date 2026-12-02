package com.example.farmapp.data.address

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tabla Room que almacena las direcciones de envío del usuario.
 * Se guardan las coordenadas (lat, lng) para alimentar al motor logístico (Google Maps API).
 */
@Entity(tableName = "addresses")
data class AddressEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    
    // Identificador opcional, ej: "Casa", "Trabajo"
    val alias: String,
    
    // Dirección en texto para mostrar en la interfaz (Ej: "Av. Larco 123")
    val streetAddress: String,
    
    // Indicaciones adicionales (Ej: "Timbre 3", "Casa con puerta roja")
    val referenceNotes: String? = null,
    
    // Coordenadas para el cálculo de distancias (IA) y para dibujar en el mapa
    val latitude: Double,
    val longitude: Double,
    
    // Indica si es la dirección preferida a mostrar al abrir el Checkout
    val isDefault: Boolean = false
)
