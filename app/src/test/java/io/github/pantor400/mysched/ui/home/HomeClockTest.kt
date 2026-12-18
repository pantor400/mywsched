package io.github.pantor400.mysched.ui.home

import io.github.pantor400.mysched.data.entity.Moment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests del estado temporal de las tarjetas de la pestaña **Hoy** ([HomeClock]).
 *
 * El cálculo solo necesita día y horas del momento, así que se construyen
 * [Moment] sueltos, sin repositorio. Las horas se escriben en minutos desde
 * medianoche para no depender de la zona horaria del equipo.
 */
class HomeClockTest {

    private fun moment(day: Int, start: Int, end: Int) = Moment(
        id = 1L, activityId = 1L, dayOfWeek = day, startMin = start, endMin = end,
    )

    @Test
    fun `days other than today stay neutral`() {
        // Mirando el jueves, un momento del martes a cualquier hora va normal.
        val m = moment(day = 2, start = 0, end = 1439)
        assertEquals(MomentClock.NEUTRAL, HomeClock.stateOf(m, todayIso = 4, nowMin = 12 * 60))
    }

    @Test
    fun `a moment runs from its start up to but not including its end`() {
        val m = moment(day = 4, start = 8 * 60, end = 9 * 60 + 30)
        assertEquals(MomentClock.RUNNING, HomeClock.stateOf(m, todayIso = 4, nowMin = 8 * 60))
        assertEquals(MomentClock.RUNNING, HomeClock.stateOf(m, todayIso = 4, nowMin = 9 * 60 + 29))
        assertEquals(MomentClock.PAST, HomeClock.stateOf(m, todayIso = 4, nowMin = 9 * 60 + 30))
        assertEquals(MomentClock.PAST, HomeClock.stateOf(m, todayIso = 4, nowMin = 23 * 60))
    }

    @Test
    fun `moments of today that have not started are not dimmed`() {
        val m = moment(day = 4, start = 18 * 60, end = 19 * 60)
        assertEquals(MomentClock.NEUTRAL, HomeClock.stateOf(m, todayIso = 4, nowMin = 9 * 60))
    }

    @Test
    fun `a moment crossing midnight is still running at the end of its day`() {
        // 23:00 -> 01:00: el cierre cae en el día siguiente, así que el jueves
        // nunca termina; el viernes ya no se juzga (es otro día de la semana).
        val m = moment(day = 4, start = 23 * 60, end = 60)
        assertEquals(MomentClock.RUNNING, HomeClock.stateOf(m, todayIso = 4, nowMin = 23 * 60))
        assertEquals(MomentClock.RUNNING, HomeClock.stateOf(m, todayIso = 4, nowMin = 23 * 60 + 59))
        assertEquals(MomentClock.NEUTRAL, HomeClock.stateOf(m, todayIso = 5, nowMin = 30))
    }

    @Test
    fun `the ticker waits exactly until the next minute`() {
        assertEquals(60_000L, HomeClock.millisUntilNextMinute(0L))
        assertEquals(1_000L, HomeClock.millisUntilNextMinute(59_000L))
        assertEquals(59_000L, HomeClock.millisUntilNextMinute(121_000L))
    }
}
