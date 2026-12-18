package io.github.pantor400.mysched

import android.app.Application
import io.github.pantor400.mysched.data.ScheduleDatabase
import io.github.pantor400.mysched.data.ScheduleRepository
import io.github.pantor400.mysched.data.prefs.AppPrefs
import io.github.pantor400.mysched.data.prefs.ColorPrefs
import io.github.pantor400.mysched.data.prefs.NotificationPrefs
import io.github.pantor400.mysched.notifications.MomentAlarmScheduler
import io.github.pantor400.mysched.notifications.MomentNotifications
import io.github.pantor400.mysched.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Application que expone un [ScheduleRepository] único para toda la app,
 * carga las [AppPrefs] al iniciar (tema + formato de hora) y mantiene las
 * alarmas de los momentos al día: crea el canal de notificaciones y, desde un
 * observador residente, reprograma cuando cambian los momentos o los ajustes
 * de avisos.
 */
class MySchedApp : Application() {

    val repository: ScheduleRepository by lazy {
        ScheduleRepository(ScheduleDatabase.get(this))
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AppPrefs.load(this)
        MomentNotifications.createChannel(this)
        WidgetUpdater.ensurePeriodic(this)
        observeAndReschedule()
    }

    /**
     * Reprograma todas las alarmas cuando cambia la lista de momentos (cualquier
     * CRUD) o los ajustes de avisos (interruptor / antelación). Un único
     * colector con [combine] evita reprogramaciones duplicadas. El proceso
     * puede morir en cualquier momento; las alarmas sobreviven hasta un
     * reinicio, que cubre [io.github.pantor400.mysched.notifications.BootReceiver].
     *
     * Los colores entran en el mismo combine porque también pintan los widgets:
     * cambiar la paleta debe repintarlos sin esperar al refresco de 15 min.
     */
    private fun observeAndReschedule() {
        appScope.launch {
            combine(
                repository.allMoments,
                NotificationPrefs.version,
                ColorPrefs.version,
            ) { _, _, _ -> Unit }
                .collect {
                    MomentAlarmScheduler.rescheduleAll(this@MySchedApp)
                    WidgetUpdater.refreshAll(this@MySchedApp)
                }
        }
    }

    companion object {
        fun from(app: Application): MySchedApp = app as MySchedApp
    }
}
