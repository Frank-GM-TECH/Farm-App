package com.example.farmapp.data.address

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) para interactuar con la tabla de direcciones de Room.
 * Al usar Flow, el Checkout se actualizará automáticamente si el usuario añade una nueva dirección.
 */
@Dao
interface AddressDao {

    /** Obtiene todas las direcciones guardadas, ordenando primero la que está por defecto. */
    @Query("SELECT * FROM addresses ORDER BY isDefault DESC, id ASC")
    fun getAllAddresses(): Flow<List<AddressEntity>>

    /** Obtiene solo la dirección preferida del usuario (si existe). */
    @Query("SELECT * FROM addresses WHERE isDefault = 1 LIMIT 1")
    fun getDefaultAddress(): Flow<AddressEntity?>

    /** Inserta o reemplaza una dirección. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAddress(address: AddressEntity)

    /** Cambia la dirección preferida de forma atómica, sin estados intermedios. */
    @Transaction
    suspend fun saveDefaultAddress(address: AddressEntity) {
        clearOtherDefaults(address.id)
        insertAddress(address.copy(isDefault = true))
    }

    /** Actualiza una dirección existente (ej: modificar las referencias). */
    @Update
    suspend fun updateAddress(address: AddressEntity)

    /** Borra una dirección de la libreta del usuario. */
    @Delete
    suspend fun deleteAddress(address: AddressEntity)

    /** 
     * Regla de negocio: Asegura que solo exista una dirección por defecto.
     * Al marcar una como 'Default', quita esa bandera a todas las demás.
     */
    @Query("UPDATE addresses SET isDefault = 0 WHERE id != :newDefaultId")
    suspend fun clearOtherDefaults(newDefaultId: Int)
}
