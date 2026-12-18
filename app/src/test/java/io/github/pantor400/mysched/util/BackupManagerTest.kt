package io.github.pantor400.mysched.util

import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Roundtrip y validaciones del backup JSON. `org.json` está disponible
 * en JVM de tests vía la dependencia `json.ref` (testImplementation).
 */
class BackupManagerTest {

    private val schedules = listOf(
        Schedule(
            id = 1, name = "Universidad 2026",
            description = "Primer semestre",
            tags = listOf("uni", "2026"),
            createdAt = 1000, updatedAt = 2000,
        ),
        Schedule(id = 2, name = "Gym", description = null, tags = emptyList()),
    )

    private val activities = listOf(
        ScheduledActivity(
            id = 10, scheduleId = 1, name = "Cálculo I",
            description = "Análisis real",
            tags = listOf("mates"),
            customFields = linkedMapOf("Lugar" to "Aula 3", "Profesor" to "García"),
            createdAt = 1500, updatedAt = 1500,
        ),
        ScheduledActivity(id = 11, scheduleId = 2, name = "Cardio", tags = emptyList()),
    )

    private val moments = listOf(
        Moment(
            id = 100, activityId = 10, dayOfWeek = 3, startMin = 510, endMin = 600,
            description = "Teoría", tags = listOf("obligatorio"),
            customFields = linkedMapOf("Aula" to "3B"),
            createdAt = 1600, updatedAt = 1600,
        ),
        Moment(id = 101, activityId = 10, dayOfWeek = 5, startMin = 660, endMin = 750),
        Moment(id = 102, activityId = 11, dayOfWeek = 6, startMin = 600, endMin = 660),
    )

    @Test
    fun roundtrip_preservesAllFields() {
        val json = BackupManager.serialize(schedules, activities, moments, exportedAt = 42L)
        val payload = BackupManager.deserialize(json)
        assertEquals(schedules, payload.schedules)
        assertEquals(activities, payload.activities)
        assertEquals(moments, payload.moments)
    }

    @Test
    fun serialize_includesVersionAndExportedAt() {
        val json = BackupManager.serialize(schedules, activities, moments, exportedAt = 999L)
        assertTrue("\"version\": 1" in json)
        assertTrue("\"exportedAt\": 999" in json)
    }

    @Test
    fun nullDescriptionRoundtripsAsNull() {
        val json = BackupManager.serialize(schedules, activities, moments)
        val payload = BackupManager.deserialize(json)
        val gym = payload.schedules.first { it.id == 2L }
        assertNull(gym.description)
    }

    @Test
    fun emptyListsSerializeAsEmptyArrays() {
        val json = BackupManager.serialize(emptyList(), emptyList(), emptyList())
        val payload = BackupManager.deserialize(json)
        assertTrue(payload.schedules.isEmpty())
        assertTrue(payload.activities.isEmpty())
        assertTrue(payload.moments.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun deserialize_rejectsWrongVersion() {
        val bad = """{"version": 999, "schedules": [], "activities": [], "moments": []}"""
        BackupManager.deserialize(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun deserialize_rejectsOrphanActivity() {
        // Actividad con scheduleId=99 inexistente.
        val bad = """
            {
              "version": 1,
              "schedules": [],
              "activities": [ { "id": 1, "scheduleId": 99, "name": "x", "tags": [], "customFields": {} } ],
              "moments": []
            }
        """.trimIndent()
        BackupManager.deserialize(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun deserialize_rejectsMalformedJson() {
        BackupManager.deserialize("esto no es json {")
    }

    /**
     * Lo que produce "Compartir horario": el mismo formato, con una sola entrada
     * en `schedules` y su subárbol. Tiene que seguir siendo un backup válido
     * (el importador no distingue el caso).
     */
    @Test
    fun singleScheduleFileIsStillAValidBackup() {
        val json = BackupManager.serialize(
            schedules = listOf(schedules.first()),
            activities = activities.filter { it.scheduleId == 1L },
            moments = moments.filter { it.activityId == 10L },
            exportedAt = 7L,
        )
        val payload = BackupManager.deserialize(json)
        assertEquals(1, payload.schedules.size)
        assertEquals(listOf(10L), payload.activities.map { it.id })
        assertEquals(listOf(100L, 101L), payload.moments.map { it.id })
    }
}
