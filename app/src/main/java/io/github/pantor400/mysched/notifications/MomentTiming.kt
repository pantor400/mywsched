package io.github.pantor400.mysched.notifications

import java.util.Calendar

/**
 * Cálculo puro de cuándo debe sonar la alarma de un momento semanal.
 *
 * Un momento recurre cada semana en su [dayOfWeek] (ISO 1=Lun..7=Dom) a las
 * [startMin] (minutos desde la medianoche local). La alarma suena
 * [leadMinutes] antes de esa hora. Este objeto no toca AlarmManager ni el
 * reloj del sistema (salvo a través de [nowMillis]), de modo que la lógica
 * queda cubierta por tests JVM.
 */
object MomentTiming {

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * Epoch millis de la próxima alarma estrictamente posterior a
     * [nowMillis]: la siguiente ocurrencia semanal (dayOfWeek, startMin)
     * menos [leadMinutes].
     *
     * Resuelve antelaciones que cruzan medianoche o día (p. ej. un momento a
     * las 00:10 con 30 min de antelación suena a las 23:40 del día previo).
     * Si la ventana de antelación de la ocurrencia de esta semana ya pasó,
     * devuelve la de la semana siguiente.
     */
    fun nextAlarmMillis(
        dayOfWeek: Int,
        startMin: Int,
        leadMinutes: Int,
        nowMillis: Long,
    ): Long {
        val todayMidnight = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayIso = isoDayOfWeek(todayMidnight)
        var daysAhead = ((dayOfWeek - todayIso) % 7 + 7) % 7
        var alarm = occurrenceMinus(todayMidnight, daysAhead, startMin, leadMinutes)
        while (alarm <= nowMillis) {
            daysAhead += 7
            alarm = occurrenceMinus(todayMidnight, daysAhead, startMin, leadMinutes)
        }
        return alarm
    }

    /** Día ISO (1=Lun..7=Dom) de un [Calendar]. */
    fun isoDayOfWeek(cal: Calendar): Int =
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> 7
            else -> cal.get(Calendar.DAY_OF_WEEK) - 1
        }

    /** Ocurrencia a las startMin de (hoy + daysAhead) menos la antelación. */
    private fun occurrenceMinus(
        todayMidnight: Calendar,
        daysAhead: Int,
        startMin: Int,
        leadMinutes: Int,
    ): Long {
        val occurrence = (todayMidnight.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, daysAhead)
            set(Calendar.HOUR_OF_DAY, startMin / 60)
            set(Calendar.MINUTE, startMin % 60)
        }
        return occurrence.timeInMillis - leadMinutes * MILLIS_PER_MINUTE
    }
}