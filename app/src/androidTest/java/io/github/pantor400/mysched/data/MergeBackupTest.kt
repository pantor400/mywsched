package io.github.pantor400.mysched.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.util.BackupManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La promesa de "importar sin borrar": un archivo cuyos ids chocan con los de
 * la BD local tiene que crear copias nuevas y rehacer las relaciones, sin tocar
 * una sola fila existente. Se comprueba contra Room real (in-memory) porque el
 * remapeo depende de que SQLite asigne las primary keys.
 */
@RunWith(AndroidJUnit4::class)
class MergeBackupTest {

    private lateinit var db: ScheduleDatabase
    private lateinit var repo: ScheduleRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ScheduleDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
    }

    @After
    fun tearDown() = db.close()

    /** Payload con ids 1 / 10 / 100, los mismos que se crearán en local. */
    private val sharedJson = BackupManager.serialize(
        schedules = listOf(
            Schedule(
                id = 1, name = "Universidad", description = null,
                tags = listOf("uni"), createdAt = 5L, updatedAt = 6L,
            ),
        ),
        activities = listOf(
            ScheduledActivity(
                id = 10, scheduleId = 1, name = "Cálculo",
                tags = listOf("mates"), customFields = mapOf("Lugar" to "Aula 3"),
                createdAt = 7L, updatedAt = 8L,
            ),
        ),
        moments = listOf(
            Moment(
                id = 100, activityId = 10, dayOfWeek = 3, startMin = 510, endMin = 600,
                description = "Teoría", tags = listOf("obligatorio"),
                customFields = mapOf("Aula" to "3B"), createdAt = 9L, updatedAt = 9L,
            ),
        ),
        exportedAt = 1L,
    )

    @Test
    fun mergeKeepsLocalRowsAndRebuildsRelations() = runBlocking {
        val localSchedule = repo.createSchedule("Local", null, listOf("mio"))
        val localActivity = repo.createActivity(localSchedule, "Gym", null, emptyList(), emptyMap())
        repo.createMoment(localActivity, 1, 600, 660, null, emptyList(), emptyMap())

        val counts = BackupManager.importMerge(repo, sharedJson)
        assertEquals(ScheduleRepository.MergeCounts(1, 1, 1), counts)

        // Nada de lo local se perdió ni se duplicó.
        assertEquals(2, repo.findSchedulesSnapshot().size)
        assertEquals(2, repo.snapshotActivities().size)
        assertEquals(2, repo.snapshotMoments().size)
        assertEquals(
            listOf("Gym"),
            repo.snapshotActivities().filter { it.scheduleId == localSchedule }.map { it.name },
        )

        // El horario importado ocupa ids nuevos y sus hijos apuntan a ellos.
        val imported = repo.findSchedulesSnapshot().first { it.name == "Universidad" }
        assertNotEquals(1L, imported.id)
        val importedActivities = repo.snapshotActivities().filter { it.scheduleId == imported.id }
        assertEquals(1, importedActivities.size)
        assertNotEquals(10L, importedActivities.first().id)
        assertEquals(mapOf("Lugar" to "Aula 3"), importedActivities.first().customFields)
        assertEquals(listOf("mates"), importedActivities.first().tags)

        val importedMoments = repo.snapshotMoments()
            .filter { it.activityId == importedActivities.first().id }
        assertEquals(1, importedMoments.size)
        assertNotEquals(100L, importedMoments.first().id)
        assertEquals(510, importedMoments.first().startMin)
        assertEquals(listOf("obligatorio"), importedMoments.first().tags)
        // Las fechas del archivo se conservan, no se sustituyen por "ahora".
        assertEquals(5L, imported.createdAt)
    }

    @Test
    fun mergingTwiceCreatesIndependentCopies() = runBlocking {
        BackupManager.importMerge(repo, sharedJson)
        val again = BackupManager.importMerge(repo, sharedJson)

        assertEquals(ScheduleRepository.MergeCounts(1, 1, 1), again)
        val university = repo.findSchedulesSnapshot().filter { it.name == "Universidad" }
        assertEquals(2, university.size)
        assertEquals(2, university.map { it.id }.distinct().size)
        assertEquals(2, repo.snapshotActivities().size)
        assertEquals(2, repo.snapshotMoments().size)
    }

    /** El modo destructivo sigue existiendo, pero sólo cuando se pide. */
    @Test
    fun replaceModeStillWipes() = runBlocking {
        repo.createSchedule("Local", null, emptyList())
        BackupManager.importReplace(repo, sharedJson)
        assertEquals(listOf("Universidad"), repo.findSchedulesSnapshot().map { it.name })
    }
}
