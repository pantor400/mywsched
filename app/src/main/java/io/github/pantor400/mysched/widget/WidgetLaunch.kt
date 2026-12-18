package io.github.pantor400.mysched.widget

import android.content.Intent
import android.os.Bundle
import androidx.core.os.bundleOf

/**
 * El puente entre tocar un widget y la pantalla de la app.
 *
 * El toque llega como [PendingIntent][android.app.PendingIntent] con extras
 * sobre el `Intent` de [io.github.pantor400.mysched.MainActivity], así que el widget no
 * necesita que la app esté viva: [requestOf] lee aquí lo que el launcher ya
 * puso en el Intent, y la actividad lo traduce a navegación.
 */
object WidgetLaunch {

    const val EXTRA_SCHEDULE = "io.github.pantor400.mysched.extra.WIDGET_SCHEDULE_ID"
    const val EXTRA_MOMENT = "io.github.pantor400.mysched.extra.WIDGET_MOMENT_ID"

    /** Día ISO (1=Lun..7=Dom) de la ocurrencia tocada: Home cambia a ese día. */
    const val EXTRA_DAY = "io.github.pantor400.mysched.extra.WIDGET_DAY"

    /** scheduleId 0 = el widget pintaba todos los horarios. */
    fun weekBundle(scheduleId: Long): Bundle = bundleOf(EXTRA_SCHEDULE to scheduleId)

    fun momentBundle(momentId: Long, dayIso: Int): Bundle =
        bundleOf(EXTRA_MOMENT to momentId, EXTRA_DAY to dayIso)

    /** Lo que pide un Intent de widget, o `null` si la app se abrió sola. */
    fun requestOf(intent: Intent?): WidgetRequest? {
        if (intent == null) return null
        val momentId = intent.getLongExtra(EXTRA_MOMENT, 0L)
        if (momentId != 0L) {
            return WidgetRequest.Moment(momentId, intent.getIntExtra(EXTRA_DAY, 0))
        }
        if (intent.hasExtra(EXTRA_SCHEDULE)) {
            return WidgetRequest.Week(intent.getLongExtra(EXTRA_SCHEDULE, 0L))
        }
        return null
    }
}

/** Destino pedido por un widget. */
sealed interface WidgetRequest {
    /** Vista semanal de [scheduleId]; 0 = la lista de horarios. */
    data class Week(val scheduleId: Long) : WidgetRequest

    /** Día [dayIso] de Home con la tarjeta de [momentId] abierta. */
    data class Moment(val momentId: Long, val dayIso: Int) : WidgetRequest
}
