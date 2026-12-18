package io.github.pantor400.mysched.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import io.github.pantor400.mysched.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reprograma las alarmas tras reiniciar el teléfono (las alarmas del
 * AlarmManager no sobreviven a un reinicio) o tras actualizar la app (el
 * sistema invalida los PendingIntents). Las alarmas solo se reprograman si los
 * avisos están activados; los widgets se repintan siempre, porque el launcher
 * restaura una foto del RemoteViews anterior que ya puede ir desactualizada.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetUpdater.updateAllNow(app)
                if (NotificationPrefs.isEnabled(app)) {
                    MomentAlarmScheduler.rescheduleAll(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}