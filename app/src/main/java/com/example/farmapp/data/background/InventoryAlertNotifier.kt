package com.example.farmapp.data.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.farmapp.MainActivity
import com.google.firebase.auth.FirebaseAuth

internal data class InventoryReview(
    val reviewedAt: Long,
    val lowStock: Int,
    val outOfStock: Int,
    val upcoming: Int,
    val expired: Int,
    val unknown: Int
) {
    val hasAlerts: Boolean get() = lowStock + outOfStock + upcoming + expired > 0
}

internal class InventoryAlertNotifier(private val context: Context) {
    private val prefs = context.getSharedPreferences("inventory_alert_reviews", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun record(uid: String, review: InventoryReview, fingerprint: String) = synchronized(lock) {
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return@synchronized
        if (review.reviewedAt < prefs.getLong("${uid}_reviewedAt", 0L)) return@synchronized
        check(prefs.edit()
            .putLong("${uid}_reviewedAt", review.reviewedAt)
            .putInt("${uid}_lowStock", review.lowStock)
            .putInt("${uid}_outOfStock", review.outOfStock)
            .putInt("${uid}_upcoming", review.upcoming)
            .putInt("${uid}_expired", review.expired)
            .putInt("${uid}_unknown", review.unknown)
            .commit())
        if (!review.hasAlerts) {
            manager.cancel(NOTIFICATION_ID)
            prefs.edit().remove("${uid}_notified").commit()
            return@synchronized
        }
        if (prefs.getString("${uid}_notified", null) == fingerprint) return@synchronized
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return@synchronized
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return@synchronized
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, "Alertas de inventario", NotificationManager.IMPORTANCE_DEFAULT
            ))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE)
                return@synchronized
        }
        val pending = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("FarmApp: alerta de inventario")
            .setContentText("Revisa el inventario para consultar las alertas detectadas.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return@synchronized
        manager.notify(NOTIFICATION_ID, notification)
        prefs.edit().putString("${uid}_notified", fingerprint).commit()
    }

    fun cancelNotification() = synchronized(lock) {
        manager.cancel(NOTIFICATION_ID)
    }

    companion object {
        private val lock = Any()
        private const val CHANNEL = "inventory_alerts"
        private const val NOTIFICATION_ID = 6006
    }
}
