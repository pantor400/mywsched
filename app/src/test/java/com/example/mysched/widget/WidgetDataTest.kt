package com.example.mysched.widget

import com.example.mysched.data.entity.Moment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Tests de la lógica pura de widgets [WidgetData].
 *
 * Fechas de referencia (diciembre 2026): 14 = lunes (ISO 1), 15 = martes (2),
 * 16 = miércoles (3), 17 = jueves (4), 18 = viernes (5), 20 = domingo (7),
 * 21 = lunes (1), 23 = miércoles de la semana siguiente. `at()` construye epoch
 * millis en la zona horaria por defecto, igual que WidgetData, así que las
 * aserciones no dependen de la zona del equipo.
 */
class WidgetDataTest {

    /** Epoch millis de una fecha/hora local (Calendar.MONTH es 0-based). */
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun moment(id: Long, day: Int, startMin: Int, endMin: Int): Moment =
        Moment(id = id, activityId = id, dayOfWeek = day, startMin = startMin, endMin = endMin)

    /** Minutos de la hora local dada, para no escribir 630 a mano. */
    private fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun `durationMin is the plain difference when it does not cross midnight`() {
        assertEquals(60, WidgetData.durationMin(moment(1, 1, hm(9), hm(10))))
        assertEquals(0, WidgetData.durationMin(moment(1, 1, hm(9), hm(9))))
    }

    @Test
    fun `durationMin wraps around midnight`() {
        // 23:00 -> 01:00 dura 120 min
        assertEquals(120, WidgetData.durationMin(moment(1, 3, hm(23), hm(1))))
        // 00:00 -> 23:59 dura 1439 min
        assertEquals(1439, WidgetData.durationMin(moment(1, 3, 0, hm(23, 59))))
    }

    @Test
    fun `nextOccurrenceStart picks the coming weekday this week`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00
        assertEquals(at(2026, 11, 18, 8, 0), WidgetData.nextOccurrenceStart(5, hm(8), now))
    }

    @Test
    fun `nextOccurrenceStart is inclusive when now is exactly the occurrence`() {
        val now = at(2026, 11, 16, 13, 0) // mié 13:00
        assertEquals(now, WidgetData.nextOccurrenceStart(3, hm(13), now))
    }

    @Test
    fun `nextOccurrenceStart rolls to next week once this week passed`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00, lunes 14 10:30 ya pasó
        assertEquals(at(2026, 11, 21, 10, 30), WidgetData.nextOccurrenceStart(1, hm(10, 30), now))
    }

    @Test
    fun `pickNextPrev returns last ended, then the next two upcoming`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00
        val moments = listOf(
            moment(1, 1, hm(9), hm(10)), // lun 14 pasado, vuelve lun 21
            moment(2, 2, hm(11), hm(11, 30)), // mar 15 11:30 = último terminado
            moment(3, 3, hm(13), hm(14)), // mié 16 13:00 = la próxima
            moment(4, 5, hm(8), hm(9)), // vie 18 08:00 = la siguiente
        )
        val picked = WidgetData.pickNextPrev(moments, now)

        assertEquals(2L, picked.previous?.moment?.id)
        assertEquals(at(2026, 11, 15, 11, 30), picked.previous?.endMillis)
        assertEquals(3L, picked.next?.moment?.id)
        assertEquals(at(2026, 11, 16, 13, 0), picked.next?.startMillis)
        assertEquals(4L, picked.later?.moment?.id)
        assertEquals(at(2026, 11, 18, 8, 0), picked.later?.startMillis)
    }

    @Test
    fun `a moment in progress is the next one`() {
        val now = at(2026, 11, 16, 12, 30) // mié 12:30, dentro de 12:00-13:00
        val picked = WidgetData.pickNextPrev(
            listOf(moment(1, 3, hm(12), hm(13)), moment(2, 5, hm(8), hm(9))),
            now,
        )
        assertEquals(1L, picked.next?.moment?.id)
        assertEquals(at(2026, 11, 16, 12, 0), picked.next?.startMillis)
        assertTrue((picked.next?.endMillis ?: 0) > now)
        assertEquals(2L, picked.later?.moment?.id)
    }

    @Test
    fun `a single weekly moment fills the three cells`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00
        val picked = WidgetData.pickNextPrev(listOf(moment(7, 1, hm(9), hm(10))), now)
        assertEquals(at(2026, 11, 14, 9, 0), picked.previous?.startMillis) // lun 14
        assertEquals(at(2026, 11, 21, 9, 0), picked.next?.startMillis) // lun 21
        assertEquals(at(2026, 11, 28, 9, 0), picked.later?.startMillis) // lun 28
    }

    @Test
    fun `previous is null while the only moment is still running`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00, dentro de 11:00-13:00
        val picked = WidgetData.pickNextPrev(listOf(moment(1, 3, hm(11), hm(13))), now)
        // La única ocurrencia reciente no ha terminado, así que no hay anterior.
        assertNull(picked.previous)
        assertEquals(at(2026, 11, 16, 11, 0), picked.next?.startMillis)
        assertEquals(at(2026, 11, 23, 11, 0), picked.later?.startMillis)
    }

    @Test
    fun `empty schedule yields an empty trio`() {
        val picked = WidgetData.pickNextPrev(emptyList(), at(2026, 11, 16, 12, 0))
        assertNull(picked.previous)
        assertNull(picked.next)
        assertNull(picked.later)
    }

    @Test
    fun `pickNextPrev resolves a midnight-crossing moment by its start day`() {
        val now = at(2026, 11, 16, 12, 0) // mié 12:00
        val picked = WidgetData.pickNextPrev(
            listOf(moment(1, 3, hm(23), hm(1))), // mié 23:00 -> jue 01:00
            now,
        )
        assertEquals(at(2026, 11, 16, 23, 0), picked.next?.startMillis)
        assertEquals(at(2026, 11, 17, 1, 0), picked.next?.endMillis)
    }

    @Test
    fun `pickNextPrev keeps input order for moments that share a start minute`() {
        val now = at(2026, 11, 16, 12, 0)
        val moments = listOf(
            moment(11, 5, hm(8), hm(9)),
            moment(10, 5, hm(8), hm(9)), // mismo horario, id menor
        )
        val picked = WidgetData.pickNextPrev(moments, now)
        // Empatan en startMillis: el orden de entrada se conserva y las dos
        // celdas futuras quedan preenchadas con los dos momentos.
        assertEquals(11L, picked.next?.moment?.id)
        assertEquals(10L, picked.later?.moment?.id)
    }

    @Test
    fun `weekly windows keep the same wall clock across a dst change`() {
        val previousZone = TimeZone.getDefault()
        try {
            // Zona con cambio de hora real: Santiago de Chile pasa a -04 la
            // noche del sábado 4 de abril de 2026.
            TimeZone.setDefault(TimeZone.getTimeZone("America/Santiago"))
            val now = at(2026, 2, 28, 12, 0) // sáb 28/03 12:00
            val picked = WidgetData.pickNextPrev(
                listOf(moment(9, 7, hm(0, 30), hm(1))), // dom 00:30 -> 01:00
                now,
            )
            assertEquals(at(2026, 2, 22, 0, 30), picked.previous?.startMillis)
            assertEquals(at(2026, 2, 29, 0, 30), picked.next?.startMillis)
            // 168 h exactas desde el 29 caerían el sáb 4 a las 23:30; la
            // ocurrencia sigue teniendo que ser domingo 05 a las 00:30.
            assertEquals(at(2026, 3, 5, 0, 30), picked.later?.startMillis)
            assertEquals(30, WidgetData.durationMin(moment(9, 7, hm(0, 30), hm(1))))
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    @Test
    fun `weekColumns groups by day and sorts each column by start`() {
        val moments = listOf(
            moment(1, 3, hm(14), hm(15)),
            moment(2, 1, hm(9), hm(10)),
            moment(3, 3, hm(8), hm(9)),
            moment(4, 3, hm(8), hm(8, 30)), // mismo inicio, más corto
        )
        val columns = WidgetData.weekColumns(moments)

        assertEquals(setOf(1, 3), columns.keys)
        // 3 y 4 arrancan a la vez; 4 termina antes, así que va primero.
        assertEquals(listOf(4L, 3L, 1L), columns[3]?.map { it.id })
        assertEquals(listOf(2L), columns[1]?.map { it.id })
    }

    @Test
    fun `daysFromToday counts natural local days`() {
        val now = at(2026, 11, 16, 23, 30) // mié 23:30
        assertEquals(0, WidgetData.daysFromToday(at(2026, 11, 16, 8, 0), now))
        assertEquals(1, WidgetData.daysFromToday(at(2026, 11, 17, 0, 5), now))
        assertEquals(5, WidgetData.daysFromToday(at(2026, 11, 21, 23, 59), now))
        assertEquals(-2, WidgetData.daysFromToday(at(2026, 11, 14, 9, 0), now))
    }

    @Test
    fun `abbreviate trims long names and leaves short ones alone`() {
        assertEquals("Matemáticas", WidgetData.abbreviate("  Matemáticas  ", 12))
        assertEquals("Matem…", WidgetData.abbreviate("Matemáticas aplicadas", 6))
        assertEquals("M", WidgetData.abbreviate("Matemáticas", 1))
    }

    @Test
    fun `contrastOn picks a readable text color for the chip background`() {
        // Fondo oscuro -> texto claro; fondo claro -> texto oscuro.
        assertEquals(0xFFFFFFFF.toInt(), WidgetData.contrastOn(0xFF1D1B20.toInt()))
        assertEquals(0xFF000000.toInt(), WidgetData.contrastOn(0xFFF7F4FC.toInt()))
        assertEquals(0xFF000000.toInt(), WidgetData.contrastOn(0xFFFFFFFF.toInt()))
    }

    @Test
    fun `isoDayOfWeek maps Calendar to 1 Mon through 7 Sun`() {
        val monday = Calendar.getInstance().apply { clear(); set(2026, 11, 14) }
        assertEquals(1, WidgetData.isoDayOfWeek(monday))
        val wednesday = Calendar.getInstance().apply { clear(); set(2026, 11, 16) }
        assertEquals(3, WidgetData.isoDayOfWeek(wednesday))
        val sunday = Calendar.getInstance().apply { clear(); set(2026, 11, 13) }
        assertEquals(7, WidgetData.isoDayOfWeek(sunday))
    }
}
