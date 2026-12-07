package com.example.farmapp.data.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** The caller supplies the authorized session UID. The Worker rechecks authorization. */
class InventoryAlertScheduler(context: Context) {
    private val manager = WorkManager.getInstance(context.applicationContext)
    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedule(uid: String) {
        require(uid.isNotBlank())
        val request = PeriodicWorkRequestBuilder<InventoryAlertWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInputData(workDataOf("uid" to uid))
            .addTag(TAG)
            .build()
        manager.enqueueUniquePeriodicWork(periodicName(uid), ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun reviewNow(uid: String) {
        require(uid.isNotBlank())
        val request = OneTimeWorkRequestBuilder<InventoryAlertWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf("uid" to uid))
            .addTag(TAG)
            .build()
        manager.enqueueUniqueWork(manualName(uid), ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(uid: String) {
        manager.cancelUniqueWork(periodicName(uid))
        manager.cancelUniqueWork(manualName(uid))
    }

    fun cancelAll() {
        manager.cancelAllWorkByTag(TAG)
    }

    companion object {
        const val TAG = "farmapp_inventory_alerts"
        fun periodicName(uid: String) = "${TAG}_periodic_$uid"
        fun manualName(uid: String) = "${TAG}_manual_$uid"
    }
}
