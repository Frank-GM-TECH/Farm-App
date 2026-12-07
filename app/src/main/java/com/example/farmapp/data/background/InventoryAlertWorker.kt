package com.example.farmapp.data.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.farmapp.FarmAppApplication
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.security.MessageDigest

/** Reviews the verified catalog, never the educational Room seed. */
class InventoryAlertWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser ?: return Result.failure()
        val uid = user.uid
        if (inputData.getString("uid") != uid) return Result.failure()
        return try {
            // Fail closed: an administrator must be granted this claim by a trusted backend.
            if (user.getIdToken(true).await().claims["admin"] != true) return Result.failure()
            val app = applicationContext as FarmAppApplication
            val snapshot = withTimeoutOrNull(30_000L) {
                app.container.catalogRealtimeSync.confirmServerSnapshot(uid)
            } ?: return if (runAttemptCount >= 3) Result.failure() else Result.retry()
            if (auth.currentUser?.uid != uid) return Result.failure()
            val today = LocalDate.now()
            val products = snapshot.products.filter { it.active }
            val stocks = products.map { InventoryAlertEvaluator.stock(it.stock) }
            val dates = products.map {
                InventoryAlertEvaluator.expiration(it.expirationDate?.let(LocalDate::parse), today)
            }
            val review = InventoryReview(
                reviewedAt = snapshot.synchronizedAtMillis,
                lowStock = stocks.count { it == InventoryAlertEvaluator.Stock.LOW },
                outOfStock = stocks.count { it == InventoryAlertEvaluator.Stock.OUT_OF_STOCK },
                upcoming = dates.count { it == InventoryAlertEvaluator.Expiration.UPCOMING },
                expired = dates.count { it == InventoryAlertEvaluator.Expiration.EXPIRED },
                unknown = dates.count { it == InventoryAlertEvaluator.Expiration.UNKNOWN }
            )
            // Include the identity and category of each alert, not just the totals.
            val entries = products.indices.flatMap { i ->
                val product = products[i]
                val stock = stocks[i]
                val date = dates[i]
                buildList {
                    if (stock != InventoryAlertEvaluator.Stock.NORMAL)
                        add("stock:${product.sku.length}:${product.sku}:$stock")
                    if (date == InventoryAlertEvaluator.Expiration.UPCOMING ||
                        date == InventoryAlertEvaluator.Expiration.EXPIRED)
                        add("date:${product.sku.length}:${product.sku}:$date:${product.expirationDate}")
                }
            }.sorted()
            val fingerprint = MessageDigest.getInstance("SHA-256")
                .digest(entries.joinToString("\n").toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (auth.currentUser?.uid != uid) return Result.failure()
            InventoryAlertNotifier(applicationContext).record(uid, review, fingerprint)
            Result.success(workDataOf(
                "reviewedAt" to review.reviewedAt,
                "lowStock" to review.lowStock,
                "outOfStock" to review.outOfStock,
                "upcoming" to review.upcoming,
                "expired" to review.expired,
                "unknown" to review.unknown
            ))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}
