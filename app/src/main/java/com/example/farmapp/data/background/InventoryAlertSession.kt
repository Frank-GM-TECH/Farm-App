package com.example.farmapp.data.background

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Application-scoped coordinator; no Activity or ViewModel is required. */
class InventoryAlertSession(context: Context) {
    private val auth = FirebaseAuth.getInstance()
    private val scheduler = InventoryAlertScheduler(context)
    private val notifier = InventoryAlertNotifier(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var check: Job? = null
    private var currentUid: String? = null
    private var started = false

    private val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        check?.cancel()
        val user = firebaseAuth.currentUser
        val uid = user?.uid
        if (currentUid != uid) {
            currentUid?.let(scheduler::cancel)
            notifier.cancelNotification()
            currentUid = uid
        }
        if (user == null) {
            scheduler.cancelAll()
            notifier.cancelNotification()
        } else {
            check = scope.launch {
                try {
                    val admin = user.getIdToken(false).await().claims["admin"] == true
                    if (auth.currentUser?.uid != user.uid) return@launch
                    if (admin) scheduler.schedule(user.uid)
                    else {
                        scheduler.cancel(user.uid)
                        notifier.cancelNotification()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Worker independently checks a fresh server token.
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        auth.addAuthStateListener(listener)
    }
}
