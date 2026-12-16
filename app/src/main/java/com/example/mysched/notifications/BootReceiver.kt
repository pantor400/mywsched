package com.example.mysched.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.mysched.data.prefs.NotificationPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reprograma las alarmas tras reiniciar el teléfono (las alarmas del
 * AlarmManager no sobreviven a un reinicio) o tras actualizar la app (el
 * sistema invalida los PendingIntents). Solo actúa si los avisos están
 * activados.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        if (!NotificationPrefs.isEnabled(context)) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MomentAlarmScheduler.rescheduleAll(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}