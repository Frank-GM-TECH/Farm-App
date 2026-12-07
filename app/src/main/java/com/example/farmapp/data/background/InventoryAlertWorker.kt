package com.example.farmapp.data.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.farmapp.FarmAppApplication
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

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
                app.container.catalogRealtimeSync.verifiedSnapshot.first {
                    it != null && it.userId == uid &&
                        System.currentTimeMillis() - it.synchronizedAtMillis in 0..300_000L
                }
            } ?: return Result.retry()
            if (auth.currentUser?.uid != uid) return Result.failure()
            val today = LocalDate.now()
            val products = snapshot.products.filter { it.active }
            val stocks = products.map { InventoryAlertEvaluator.stock(it.stock) }
            val dates = products.map {
                InventoryAlertEvaluator.expiration(it.expirationDate?.let(LocalDate::parse), today)
            }
            Result.success(workDataOf(
                "reviewedAt" to System.currentTimeMillis(),
                "lowStock" to stocks.count { it == InventoryAlertEvaluator.Stock.LOW },
                "outOfStock" to stocks.count { it == InventoryAlertEvaluator.Stock.OUT_OF_STOCK },
                "upcoming" to dates.count { it == InventoryAlertEvaluator.Expiration.UPCOMING },
                "expired" to dates.count { it == InventoryAlertEvaluator.Expiration.EXPIRED },
                "unknown" to dates.count { it == InventoryAlertEvaluator.Expiration.UNKNOWN }
            ))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}
