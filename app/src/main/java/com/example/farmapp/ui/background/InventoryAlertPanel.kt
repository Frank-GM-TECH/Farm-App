package com.example.farmapp.ui.background

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.farmapp.data.background.InventoryAlertScheduler
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.DateFormat
import java.util.Date

@Composable
internal fun InventoryAlertPanel() {
    val context = LocalContext.current.applicationContext
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    var authorizedUid by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Verificando acceso…") }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            uid = it.currentUser?.uid
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    LaunchedEffect(uid) {
        authorizedUid = null
        status = "Verificando acceso…"
        val user = auth.currentUser
        try {
            if (user != null && user.getIdToken(true).await().claims["admin"] == true &&
                auth.currentUser?.uid == user.uid) {
                authorizedUid = user.uid
                InventoryAlertScheduler(context).schedule(user.uid)
            } else status = "Disponible solo para administradores."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            status = "No se pudo verificar el acceso. Vuelve a abrir esta pantalla."
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Alertas de inventario", style = MaterialTheme.typography.titleLarge)
            val admin = authorizedUid
            if (admin == null || admin != uid) {
                Text(status)
            } else {
                key(admin) { AuthorizedInventoryPanel(context, admin) }
            }
        }
    }
}

@Composable
private fun AuthorizedInventoryPanel(context: Context, uid: String) {
    val scheduler = remember(context) { InventoryAlertScheduler(context) }
    val prefs = remember(context) {
        context.getSharedPreferences("inventory_alert_reviews", Context.MODE_PRIVATE)
    }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val values = remember(revision, uid) { prefs.all }
    val reviewedAt = values["${uid}_reviewedAt"] as? Long ?: 0L
    val manager = remember(context) { WorkManager.getInstance(context) }
    val manual by remember(uid) {
        manager.getWorkInfosForUniqueWorkFlow(InventoryAlertScheduler.manualName(uid))
    }.collectAsState(initial = emptyList())
    val periodic by remember(uid) {
        manager.getWorkInfosForUniqueWorkFlow(InventoryAlertScheduler.periodicName(uid))
    }.collectAsState(initial = emptyList())
    val running = manual.any { !it.state.isFinished }
    val monitoring = periodic.any { !it.state.isFinished }
    var notifications by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    Text(if (monitoring) "Monitoreo programado cada 12 horas" else "Monitoreo no programado")
    Text(if (reviewedAt == 0L) "Todavía no hay revisiones verificadas"
        else "Última revisión: " + DateFormat.getDateTimeInstance().format(Date(reviewedAt)))
    if (reviewedAt != 0L) {
        listOf("lowStock" to "Stock bajo", "outOfStock" to "Agotados",
            "upcoming" to "Próximos a vencer", "expired" to "Vencidos",
            "unknown" to "Sin fecha registrada").forEach { (key, label) ->
            Text("$label: ${values["${uid}_$key"] as? Int ?: 0}")
        }
    }
    Text(when {
        running -> "Revisión solicitada o en ejecución"
        manual.any { it.state == WorkInfo.State.SUCCEEDED } -> "Revisión manual completada"
        manual.any { it.state == WorkInfo.State.FAILED } -> "La revisión manual falló"
        else -> "Puedes solicitar una revisión manual"
    })
    Button(onClick = { scheduler.reviewNow(uid) }, enabled = !running,
        modifier = Modifier.fillMaxWidth()) { Text("Revisar ahora") }
    Text(if (notifications) "Notificaciones habilitadas" else "Notificaciones deshabilitadas")
    if (!notifications && Build.VERSION.SDK_INT >= 33) {
        OutlinedButton(onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
            modifier = Modifier.fillMaxWidth()) { Text("Permitir notificaciones") }
    }
    Text("La ejecución depende de las condiciones de Android y de la conexión a Internet.",
        style = MaterialTheme.typography.bodySmall)
}
