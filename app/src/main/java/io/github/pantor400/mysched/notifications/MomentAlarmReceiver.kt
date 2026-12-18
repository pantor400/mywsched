package io.github.pantor400.mysched.notifications

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.pantor400.mysched.MySchedApp
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Recibe la alarma de un momento: publica el aviso (si sigue existiendo el
 * momento y los avisos están activos) y programa la ocurrencia de la semana
 * siguiente, porque los momentos son recurrentes.
 */
class MomentAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        AlarmLog.d("onReceive action=${intent.action}")
        if (intent.action != ACTION_MOMENT_ALARM) return
        val momentId = intent.getLongExtra(EXTRA_MOMENT_ID, -1L)
        if (momentId < 0) return
        if (!NotificationPrefs.isEnabled(context)) {
            AlarmLog.d("avisos desactivados, se ignora")
            return
        }

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = MySchedApp.from(appContext as Application).repository
                val moment = repo.findMoment(momentId) ?: return@launch
                AlarmLog.d("momento $momentId encontrado, publicando aviso")
                val activity = repo.findActivity(moment.activityId)
                val schedule = activity?.let { repo.findSchedule(it.scheduleId) }
                val shown = MomentNotifications.show(
                    ctx = appContext,
                    moment = moment,
                    activityName = activity?.name.orEmpty(),
                    scheduleName = schedule?.name.orEmpty(),
                )
                AlarmLog.d("aviso publicado=$shown")
                MomentAlarmScheduler.scheduleMoment(appContext, moment)
            } finally {
                pending.finish()
            }
        }
    }
}