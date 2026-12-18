package io.github.pantor400.mysched.notifications

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val ACTION_MOMENT_ALARM = "io.github.pantor400.mysched.MOMENT_ALARM"
const val EXTRA_MOMENT_ID = "moment_id"

/**
 * Programa y cancela las alarmas de los momentos con [AlarmManager].
 *
 * El código de petición es el id del momento, así cancelar y reprogramar
 * siempre apuntan al mismo [PendingIntent]. Se usa alarma exacta
 * (`setExactAndAllowWhileIdle`) cuando el sistema lo permite y se cae a
 * inexacta (`setAndAllowWhileIdle`) si el usuario no concedió «Alarmas y
 * recordatorios» (Android 12+).
 */
object MomentAlarmScheduler {

    /** Serializa reprogramaciones: el observador puede emitir varias veces seguidas. */
    private val rescheduleMutex = Mutex()

    private fun alarmManager(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    private fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager(ctx).canScheduleExactAlarms()

    private fun pendingIntentFor(ctx: Context, momentId: Long): PendingIntent {
        val intent = Intent(ctx, MomentAlarmReceiver::class.java).apply {
            action = ACTION_MOMENT_ALARM
            putExtra(EXTRA_MOMENT_ID, momentId)
        }
        // FLAG_IMMUTABLE existe desde API 23 y minSdk es 24: no hace falta
        // comprobar la versión.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, momentId.toInt(), intent, flags)
    }

    /** Programa la próxima alarma de un momento según la antelación vigente. */
    fun scheduleMoment(ctx: Context, moment: Moment) {
        if (!NotificationPrefs.isEnabled(ctx)) return
        val lead = NotificationPrefs.leadMinutes(ctx)
        val triggerAt = MomentTiming.nextAlarmMillis(
            moment.dayOfWeek,
            moment.startMin,
            lead,
            System.currentTimeMillis(),
        )
        val am = alarmManager(ctx)
        val pi = pendingIntentFor(ctx, moment.id)
        val exact = canScheduleExact(ctx)
        AlarmLog.d("programa momento ${moment.id}: trigger=$triggerAt lead=$lead exacta=$exact")
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancelMoment(ctx: Context, momentId: Long) {
        alarmManager(ctx).cancel(pendingIntentFor(ctx, momentId))
    }

    /**
     * Reprograma todos los momentos de la base de datos: cancela las alarmas
     * vigentes y, si los avisos están activados, programa la próxima de cada
     * momento. Se invoca al arrancar, al cambiar datos o preferencias y tras
     * un reinicio. Los momentos borrados dejan una alarma huérfana que, al
     * dispararse, no encuentra el momento y no hace nada.
     */
    suspend fun rescheduleAll(ctx: Context) {
        rescheduleMutex.withLock {
            withContext(Dispatchers.IO) {
                val repo = MySchedApp.from(ctx.applicationContext as Application).repository
                val moments = repo.snapshotMoments()
                val enabled = NotificationPrefs.isEnabled(ctx)
                AlarmLog.d("rescheduleAll: ${moments.size} momentos, enabled=$enabled")
                for (moment in moments) {
                    cancelMoment(ctx, moment.id)
                    if (enabled) scheduleMoment(ctx, moment)
                }
            }
        }
    }
}