package io.github.pantor400.mysched.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Tests del cálculo puro de alarmas de [MomentTiming].
 *
 * Fechas de referencia (diciembre 2026): 14 = lunes (ISO 1), 15 = martes (2),
 * 16 = miércoles (3), 20 = domingo (7), 21 = lunes (1). `at()` construye
 * epoch millis en la zona horaria por defecto, igual que hace MomentTiming,
 * por lo que las comparaciones son independientes de la zona del equipo.
 */
class MomentTimingTest {

    /** Epoch millis de una fecha/hora local (Calendar.MONTH es 0-based). */
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `alarm fires lead minutes before the occurrence on the matching weekday`() {
        val now = at(2026, 11, 14, 8, 0) // lun 08:00
        val alarm = MomentTiming.nextAlarmMillis(
            dayOfWeek = 1, startMin = 630, leadMinutes = 15, nowMillis = now,
        )
        assertEquals(at(2026, 11, 14, 10, 15), alarm) // lun 10:30 - 15 min
        assertTrue(alarm > now)
    }

    @Test
    fun `passes to the next week when this week's window already elapsed`() {
        val now = at(2026, 11, 14, 12, 0) // lun 12:00, tras el momento de 10:30
        val alarm = MomentTiming.nextAlarmMillis(1, 630, 15, now)
        assertEquals(at(2026, 11, 21, 10, 15), alarm) // lun siguiente 10:30 - 15
    }

    @Test
    fun `selects the upcoming matching weekday`() {
        val now = at(2026, 11, 14, 8, 0) // lun
        val alarm = MomentTiming.nextAlarmMillis(3, 540, 10, now) // mié 09:00 - 10
        assertEquals(at(2026, 11, 16, 8, 50), alarm) // mié 16 08:50
    }

    @Test
    fun `lead crossing midnight fires the previous day`() {
        val now = at(2026, 11, 14, 23, 0) // lun 23:00
        val alarm = MomentTiming.nextAlarmMillis(2, 10, 30, now) // mar 00:10 - 30
        assertEquals(at(2026, 11, 14, 23, 40), alarm) // lun 23:40 para el mar 00:10
        assertTrue(alarm > now)
    }

    @Test
    fun `zero lead means the alarm is at the occurrence itself`() {
        val now = at(2026, 11, 14, 8, 0)
        val alarm = MomentTiming.nextAlarmMillis(1, 630, 0, now)
        assertEquals(at(2026, 11, 14, 10, 30), alarm)
    }

    @Test
    fun `weekly occurrence at midnight with lead lands the previous evening`() {
        val now = at(2026, 11, 14, 23, 59) // lun 23:59
        val alarm = MomentTiming.nextAlarmMillis(1, 0, 5, now) // lun 00:00 - 5
        assertEquals(at(2026, 11, 20, 23, 55), alarm) // dom 20 23:55 para lun 21 00:00
        assertTrue(alarm > now)
    }

    @Test
    fun `isoDayOfWeek maps Calendar to 1 Mon through 7 Sun`() {
        val monday = Calendar.getInstance().apply { clear(); set(2026, 11, 14) }
        assertEquals(1, MomentTiming.isoDayOfWeek(monday))
        val wednesday = Calendar.getInstance().apply { clear(); set(2026, 11, 16) }
        assertEquals(3, MomentTiming.isoDayOfWeek(wednesday))
        val sunday = Calendar.getInstance().apply { clear(); set(2026, 11, 13) }
        assertEquals(7, MomentTiming.isoDayOfWeek(sunday))
    }
}