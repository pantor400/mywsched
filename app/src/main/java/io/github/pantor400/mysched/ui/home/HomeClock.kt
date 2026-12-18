package io.github.pantor400.mysched.ui.home

import io.github.pantor400.mysched.data.entity.Moment

/**
 * Qué dice el reloj de un momento de la lista de **Hoy**.
 *
 * [NEUTRAL] también cubre «aún no ha empezado»: una tarjeta del futuro no debe
 * distinguirse de una de otro día, ambas van normales.
 */
enum class MomentClock { NEUTRAL, RUNNING, PAST }

/**
 * Cálculo puro del estado temporal de las tarjetas de la pestaña Hoy, separado
 * del adaptador para poder cubrirlo con tests JVM ([MomentClock] no toca vistas).
 *
 * Solo juzga el día que de verdad es hoy: la lista es un horario semanal
 * recurrente, no un historial, así que marcar como «pasadas» los momentos del
 * lunes mientras se mira el jueves mezclaría dos ideas distintas. El día y la hora
 * los aportan [Moment.todayIsoDay] y [Moment.nowMinutes] desde el adaptador.
 */
object HomeClock {

    private const val MINUTES_PER_DAY = 1440

    /** Milisegundos que faltan para entrar en el minuto siguiente de [nowMillis]. */
    fun millisUntilNextMinute(nowMillis: Long): Long = 60_000L - nowMillis % 60_000L

    /**
     * Estado de [moment] sabiendo que son las [nowMin] del día ISO [todayIso].
     *
     * Un momento que cruza medianoche cierra pasado el día (`endMin + 1440`),
     * así que sigue en pie hasta su hora de salida del día siguiente; juzgado
     * dentro de su propio día nunca llega a terminarse.
     */
    fun stateOf(moment: Moment, todayIso: Int, nowMin: Int): MomentClock {
        if (moment.dayOfWeek != todayIso) return MomentClock.NEUTRAL
        val end = moment.endMin + if (moment.crossesMidnight) MINUTES_PER_DAY else 0
        return when {
            nowMin >= end -> MomentClock.PAST
            nowMin >= moment.startMin -> MomentClock.RUNNING
            else -> MomentClock.NEUTRAL
        }
    }
}
