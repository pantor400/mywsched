package io.github.pantor400.mysched.ui.horarios.weekly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cálculo puro de la vista semanal (rango de horas y carriles); no necesita Android. */
class WeeklyScheduleModelTest {

    private fun block(
        id: Long = 1L,
        day: Int = 1,
        start: Int,
        end: Int,
        name: String = "Actividad",
    ) = WeeklyBlock(
        momentId = id,
        activityName = name,
        dayOfWeek = day,
        startMin = start,
        endMin = end,
    )

    @Test
    fun emptyBlocks_haveNoRange() {
        assertNull(weeklyHourRange(emptyList()))
    }

    @Test
    fun range_spansFromEarliestStartHourToLatestEndHour() {
        val blocks = listOf(
            block(1, 1, 8 * 60, 9 * 60 + 30),
            block(2, 5, 18 * 60 + 30, 20 * 60),
        )
        val range = weeklyHourRange(blocks)!!
        assertEquals(8, range.startHour)
        assertEquals(20, range.endHour)
        assertEquals(12, range.hourCount)
        assertEquals(8 * 60, range.startMin)
        assertEquals(20 * 60, range.endMin)
    }

    @Test
    fun range_roundsStartDownAndEndUp() {
        val range = weeklyHourRange(listOf(block(start = 8 * 60 + 30, end = 18 * 60 + 20)))!!
        assertEquals(8, range.startHour)
        assertEquals(19, range.endHour)
    }

    @Test
    fun range_crossingMidnightClampsToEndOfDay() {
        val block = block(day = 6, start = 23 * 60, end = 60)
        assertEquals(MINUTES_PER_DAY, block.effectiveEndMin())

        val range = weeklyHourRange(listOf(block))!!
        assertEquals(23, range.startHour)
        assertEquals(24, range.endHour)
        assertEquals(1, range.hourCount)
    }

    @Test
    fun range_singleShortMomentAtMidnight() {
        val range = weeklyHourRange(listOf(block(start = 0, end = 30)))!!
        assertEquals(0, range.startHour)
        assertEquals(1, range.endHour)
    }

    @Test
    fun range_zeroDurationStillShowsOneHourRow() {
        val range = weeklyHourRange(listOf(block(start = 9 * 60, end = 9 * 60)))!!
        assertEquals(9, range.startHour)
        assertEquals(10, range.endHour)
    }

    @Test
    fun columnWidth_neverGoesBelowTheMinimum() {
        // Pantalla estrecha (móvil real, 360dp): 7 columnas sin mínimo quedarían
        // a ~43dp y los recuadros se verían delgados.
        val width = weeklyColumnWidth(screenWidthPx = 720f, gutterPx = 112f, minColumnPx = 192f)
        assertEquals(192f, width, 0.01f)
    }

    @Test
    fun columnWidth_fillsTheScreenWhenThereIsRoom() {
        // Pantalla ancha (tablet): sobra espacio y las columnas se reparten sin huecos.
        val width = weeklyColumnWidth(screenWidthPx = 2560f, gutterPx = 112f, minColumnPx = 192f)
        assertEquals((2560f - 112f) / DAYS_PER_WEEK, width, 0.01f)
    }

    @Test
    fun lanes_emptyDayHasNoPlacement() {
        assertEquals(emptyList<Any>(), weeklyLanes(emptyList()))
    }

    @Test
    fun lanes_twoOverlappingBlocksSplitTheColumn() {
        val placed = weeklyLanes(
            listOf(
                block(1, start = 8 * 60, end = 9 * 60 + 30),
                block(2, start = 9 * 60, end = 10 * 60),
            ),
        )
        assertEquals(listOf(0, 1), placed.map { it.lane })
        assertEquals(listOf(2, 2), placed.map { it.laneCount })
        assertEquals(listOf(0, 0), placed.map { it.cluster })
    }

    @Test
    fun lanes_touchingBlocksDoNotShareCluster() {
        val placed = weeklyLanes(
            listOf(
                block(1, start = 8 * 60, end = 9 * 60),
                block(2, start = 9 * 60, end = 10 * 60),
            ),
        )
        assertEquals(listOf(0, 1), placed.map { it.cluster })
        assertEquals(listOf(0, 0), placed.map { it.lane })
        assertEquals(listOf(1, 1), placed.map { it.laneCount })
    }

    @Test
    fun lanes_chainedOverlapStaysInOneClusterAndReusesFreeLane() {
        val placed = weeklyLanes(
            listOf(
                block(1, start = 8 * 60, end = 10 * 60),
                block(2, start = 9 * 60, end = 11 * 60),
                block(3, start = 10 * 60, end = 12 * 60),
            ),
        )
        // El tercero arranca justo cuando termina el primero: puede reutilizar su
        // carril, así que el clúster sigue teniendo dos carriles.
        assertEquals(listOf(0, 0, 0), placed.map { it.cluster })
        assertEquals(listOf(0, 1, 0), placed.map { it.lane })
        assertEquals(listOf(2, 2, 2), placed.map { it.laneCount })
        assertEquals(listOf(1L, 2L, 3L), placed.map { it.block.momentId })
    }

    @Test
    fun lanes_unorderedInputComesOutSortedByStart() {
        val placed = weeklyLanes(
            listOf(
                block(3, start = 12 * 60, end = 13 * 60),
                block(1, start = 8 * 60, end = 9 * 60),
                block(2, start = 10 * 60, end = 11 * 60),
            ),
        )
        assertEquals(listOf(1L, 2L, 3L), placed.map { it.block.momentId })
        assertEquals(listOf(0, 1, 2), placed.map { it.cluster })
    }

    @Test
    fun lanes_crossMidnightOccupiesUntilEndOfDay() {
        val placed = weeklyLanes(
            listOf(
                block(1, day = 6, start = 23 * 60, end = 60),        // 23:00 -> 01:00
                block(2, day = 6, start = 22 * 60 + 30, end = 23 * 60 + 30),
            ),
        )
        // 22:30-23:30 se solapa con 23:00-24:00: dos carriles, y el bloque largo
        // manda aunque su `endMin` (60) sea menor que el inicio.
        assertEquals(listOf(2L, 1L), placed.map { it.block.momentId })
        assertEquals(listOf(0, 0), placed.map { it.cluster })
        assertEquals(listOf(0, 1), placed.map { it.lane })
        assertEquals(listOf(2, 2), placed.map { it.laneCount })
    }

    @Test
    fun lanes_noTwoBlocksOfTheSameLaneOverlap() {
        val day = listOf(
            block(1, start = 8 * 60, end = 12 * 60),
            block(2, start = 9 * 60, end = 9 * 60 + 30),
            block(3, start = 9 * 60 + 15, end = 11 * 60),
            block(4, start = 10 * 60, end = 13 * 60),
            block(5, start = 14 * 60, end = 15 * 60),
        )
        val placed = weeklyLanes(day)
        for (a in placed.indices) for (b in placed.indices) {
            if (a >= b) continue
            if (placed[a].cluster != placed[b].cluster) continue
            if (placed[a].lane != placed[b].lane) continue
            val first = placed[a].block
            val second = placed[b].block
            val firstEnd = maxOf(first.effectiveEndMin(), first.clampedStartMin())
            assertTrue(second.clampedStartMin() >= firstEnd)
        }
    }
}
