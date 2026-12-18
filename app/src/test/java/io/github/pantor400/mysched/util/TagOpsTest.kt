package io.github.pantor400.mysched.util

import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de las operaciones puras sobre etiquetas embebidas (CSV).
 * No requiere Room ni Android; se corre en JVM puro.
 */
class TagOpsTest {

    private val sched1 = Schedule(id = 1, name = "Uni", tags = listOf("2026", "obligatorio"))
    private val sched2 = Schedule(id = 2, name = "Gym", tags = listOf("personal"))
    private val act1 = ScheduledActivity(id = 10, scheduleId = 1, name = "Cálculo", tags = listOf("matemáticas", "2026"))
    private val act2 = ScheduledActivity(id = 11, scheduleId = 2, name = "Cardio", tags = emptyList())
    private val mom1 = Moment(id = 100, activityId = 10, dayOfWeek = 3, startMin = 510, endMin = 600, tags = listOf("aula3"))
    private val mom2 = Moment(id = 101, activityId = 11, dayOfWeek = 5, startMin = 420, endMin = 480, tags = listOf("2026"))

    private val allSched = listOf(sched1, sched2)
    private val allAct = listOf(act1, act2)
    private val allMom = listOf(mom1, mom2)

    @Test
    fun collectTags_deduplicates_andSortsCaseInsensitive() {
        val tags = collectTags(allSched, allAct, allMom)
        // 2026 aparece en los tres; "aula3", "matemáticas", "obligatorio", "personal".
        assertEquals(listOf("2026", "aula3", "matemáticas", "obligatorio", "personal"), tags)
    }

    @Test
    fun collectTags_returnsEmptyWhenNoTags() {
        val tags = collectTags(
            listOf(sched1.copy(tags = emptyList())),
            listOf(act2),
            listOf(mom1.copy(tags = emptyList())),
        )
        // sólo "aula3" sigue en mom1? No: mom1 copiado sin tags.
        // sched1 copiado sin tags, act2 sin tags.
        assertTrue(tags.isEmpty())
    }

    @Test
    fun renameTag_updatesAllThreeTables_andDedupes() {
        // "2026" -> "2027" afecta a sched1, act1, mom2.
        val diff = renameTagIn(allSched, allAct, allMom, old = "2026", new = "2027", ts = 1234)
        assertEquals(1, diff.schedules.size)
        assertEquals(1, diff.activities.size)
        assertEquals(1, diff.moments.size)

        val newSched = diff.schedules.first()
        // El swap conserva el orden original: "2026" estaba primero, así que "2027" queda primero.
        assertEquals(listOf("2027", "obligatorio"), newSched.tags)
        assertEquals(1234L, newSched.updatedAt)

        val newAct = diff.activities.first()
        assertEquals(listOf("matemáticas", "2027"), newAct.tags)

        val newMom = diff.moments.first()
        assertEquals(listOf("2027"), newMom.tags)
    }

    @Test
    fun renameTag_noOpWhenMissingOrIdentical() {
        // old inexistente → diff vacío
        val missing = renameTagIn(allSched, allAct, allMom, old = "nope", new = "ok", ts = 0)
        assertTrue(missing.isEmpty)
        // old == new → no-op
        val same = renameTagIn(allSched, allAct, allMom, old = "2026", new = "2026", ts = 0)
        assertTrue(same.isEmpty)
    }

    @Test
    fun removeTag_stripsFromAllTables() {
        val diff = removeTagFrom(allSched, allAct, allMom, tag = "2026", ts = 999)
        assertEquals(1, diff.schedules.size)
        assertEquals(1, diff.activities.size)
        assertEquals(1, diff.moments.size)
        assertFalse("2026" in diff.schedules.first().tags)
        assertFalse("2026" in diff.activities.first().tags)
        assertFalse("2026" in diff.moments.first().tags)
        // Las demás tags siguen.
        assertTrue("obligatorio" in diff.schedules.first().tags)
        assertTrue("matemáticas" in diff.activities.first().tags)
    }
}
