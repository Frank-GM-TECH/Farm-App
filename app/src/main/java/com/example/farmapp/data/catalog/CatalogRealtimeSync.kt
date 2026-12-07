package com.example.farmapp.data.catalog

import android.util.Log
import java.time.LocalDate
import java.time.format.DateTimeParseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Instantánea cuya procedencia del servidor quedó confirmada.
 * Se publica solo después de guardar correctamente los mismos productos en Room.
 */
data class VerifiedCatalogSnapshot(
    val userId: String,
    val products: List<CatalogProductEntity>,
    val synchronizedAtMillis: Long
)

/**
 * Escucha los productos activos de Firestore y actualiza la caché Room.
 * Usa una única instancia a nivel de Application.
 * No confirma compras ni modifica el stock remoto.
 */
class CatalogRealtimeSync(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val dao: CatalogProductDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private var registration: ListenerRegistration? = null
    private var listenerUserId: String? = null
    private var generation = 0L
    private var started = false

    private val _verifiedSnapshot = MutableStateFlow<VerifiedCatalogSnapshot?>(null)
    val verifiedSnapshot: StateFlow<VerifiedCatalogSnapshot?> = _verifiedSnapshot.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        listenFor(firebaseAuth.currentUser?.uid)
    }

    fun start() {
        if (started) return
        started = true
        auth.addAuthStateListener(authListener)
    }

    fun stop() {
        if (!started) return
        started = false
        auth.removeAuthStateListener(authListener)
        registration?.remove()
        registration = null
        listenerUserId = null
        _verifiedSnapshot.value = null
        generation++
        scope.cancel()
    }

    /** Request a server confirmation without restarting the realtime listener.
     * The listener remains the sole writer of the Room catalog.
     */
    suspend fun confirmServerSnapshot(uid: String): VerifiedCatalogSnapshot? {
        if (auth.currentUser?.uid != uid) return null
        val snapshot = firestore.collection("products")
            .whereEqualTo("active", true)
            .get(Source.SERVER).await()
        if (snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites()) return null
        val products = parseProducts(snapshot.documents)
        if (auth.currentUser?.uid != uid) return null
        return VerifiedCatalogSnapshot(uid, products, System.currentTimeMillis())
    }

    private fun parseProducts(documents: List<com.google.firebase.firestore.DocumentSnapshot>): List<CatalogProductEntity> {
        val products = documents.map { doc ->
            val sku = doc.getString("sku") ?: error("SKU ausente")
            val name = doc.getString("name") ?: error("Nombre ausente")
            val category = doc.getString("category") ?: error("Categoría ausente")
            val price = doc.getLong("priceCents") ?: error("Precio ausente")
            val stockLong = doc.getLong("stock") ?: error("Stock ausente")
            require(doc.id == sku && sku.isNotBlank() && name.isNotBlank() && category.isNotBlank())
            require(price >= 0 && stockLong in 0..Int.MAX_VALUE.toLong())
            require(doc.getBoolean("active") == true)
            CatalogProductEntity(
                sku = sku,
                barcode = doc.getString("barcode"),
                name = name,
                description = doc.getString("description") ?: "",
                category = category,
                priceCents = price,
                stock = stockLong.toInt(),
                imageUrl = doc.getString("imageUrl"),
                active = true,
                expirationDate = normalizeExpirationDate(doc.get("expirationDate"))
            )
        }
        require(products.map { it.sku }.distinct().size == products.size)
        val barcodes = products.mapNotNull { it.barcode?.takeIf(String::isNotBlank) }
        require(barcodes.distinct().size == barcodes.size)
        return products
    }

    private fun listenFor(uid: String?) {
        if (uid == listenerUserId && registration != null) return
        registration?.remove()
        registration = null
        listenerUserId = uid
        // Una nueva sesión no puede reutilizar resultados de otra cuenta.
        _verifiedSnapshot.value = null
        generation++
        val currentGeneration = generation
        if (uid == null) return

        registration = firestore.collection("products")
            .whereEqualTo("active", true)
            // Si el servidor confirma los mismos productos que la caché,
            // solo cambia metadata.isFromCache. Sin INCLUDE no llega ese
            // evento y los dashboards quedan vacíos hasta modificar stock.
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w("FarmAppCatalogSync", "Sincronización interrumpida; se conserva Room", error)
                    return@addSnapshotListener
                }
                // Una instantánea en caché no demuestra el catálogo completo del servidor.
                if (snapshot == null || snapshot.metadata.isFromCache) return@addSnapshotListener

                val parsed = try {
                    parseProducts(snapshot.documents)
                } catch (e: Exception) {
                    Log.e("FarmAppCatalogSync", "Instantánea inválida; no se modifica Room", e)
                    return@addSnapshotListener
                }

                scope.launch {
                    writeMutex.withLock {
                        if (started && generation == currentGeneration && auth.currentUser?.uid == uid) {
                            try {
                                dao.replaceActiveSnapshot(parsed)
                                _verifiedSnapshot.value = VerifiedCatalogSnapshot(
                                    userId = uid,
                                    products = parsed,
                                    synchronizedAtMillis = System.currentTimeMillis()
                                )
                            } catch (e: Exception) {
                                Log.e("FarmAppCatalogSync", "Error al actualizar Room", e)
                            }
                        }
                    }
                }
            }
    }
}

/** Optional metadata must not invalidate an otherwise valid catalog snapshot. */
internal fun normalizeExpirationDate(value: Any?): String? {
    if (value !is String || !Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) return null
    return try {
        LocalDate.parse(value).toString()
    } catch (_: DateTimeParseException) {
        null
    }
}
