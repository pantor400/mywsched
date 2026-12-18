package io.github.pantor400.mysched.data

import androidx.room.withTransaction
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import io.github.pantor400.mysched.data.projection.MomentWithActivity
import io.github.pantor400.mysched.util.collectTags
import io.github.pantor400.mysched.util.removeTagFrom
import io.github.pantor400.mysched.util.renameTagIn
import kotlinx.coroutines.flow.Flow

/**
 * Fachada única sobre la base de datos. Los ViewModels no hablan
 * directamente con los DAOs.
 */
class ScheduleRepository(private val db: ScheduleDatabase) {

    // ---------- Schedules ----------
    val schedules: Flow<List<Schedule>> = db.scheduleDao().observeAll()
    fun schedule(id: Long): Flow<Schedule?> = db.scheduleDao().observeById(id)
    suspend fun findSchedule(id: Long): Schedule? = db.scheduleDao().byId(id)
    suspend fun findSchedulesSnapshot(): List<Schedule> = db.scheduleDao().snapshotAll()

    suspend fun createSchedule(name: String, description: String?, tags: List<String>): Long {
        val now = System.currentTimeMillis()
        return db.scheduleDao().insert(
            Schedule(name = name, description = description, tags = tags, createdAt = now, updatedAt = now)
        )
    }

    suspend fun updateSchedule(entity: Schedule) =
        db.scheduleDao().update(entity.copy(updatedAt = System.currentTimeMillis()))

    suspend fun renameSchedule(id: Long, name: String) =
        db.scheduleDao().rename(id, name, System.currentTimeMillis())

    suspend fun deleteSchedule(id: Long) = db.scheduleDao().deleteById(id)

    // ---------- Activities ----------
    fun activitiesFor(scheduleId: Long): Flow<List<ScheduledActivity>> =
        db.activityDao().observeForSchedule(scheduleId)

    /** Todas las actividades (para dropdowns globales). */
    val allActivities: Flow<List<ScheduledActivity>> = db.activityDao().observeAll()

    /** Actividad reactiva por id (para pantallas de detalle). */
    fun activity(id: Long): Flow<ScheduledActivity?> = db.activityDao().observeById(id)

    suspend fun findActivity(id: Long): ScheduledActivity? = db.activityDao().byId(id)

    suspend fun createActivity(
        scheduleId: Long,
        name: String,
        description: String?,
        tags: List<String>,
        customFields: Map<String, String>,
    ): Long {
        val now = System.currentTimeMillis()
        return db.activityDao().insert(
            ScheduledActivity(
                scheduleId = scheduleId,
                name = name,
                description = description,
                tags = tags,
                customFields = customFields,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateActivity(entity: ScheduledActivity) =
        db.activityDao().update(entity.copy(updatedAt = System.currentTimeMillis()))

    suspend fun renameActivity(id: Long, name: String) =
        db.activityDao().rename(id, name, System.currentTimeMillis())

    suspend fun deleteActivity(id: Long) = db.activityDao().deleteById(id)

    // ---------- Moments ----------
    /** Todos los momentos; el programador de alarmas los observa para reprogramar. */
    val allMoments: Flow<List<Moment>> = db.momentDao().observeAll()

    fun momentsFor(activityId: Long): Flow<List<Moment>> =
        db.momentDao().observeForActivity(activityId)

    /** Snapshot puntual (para la bottom sheet de Home). */
    suspend fun momentsSnapshot(activityId: Long): List<Moment> =
        db.momentDao().snapshotForActivity(activityId)

    fun momentsForDay(dayOfWeek: Int): Flow<List<MomentWithActivity>> =
        db.momentDao().observeForDay(dayOfWeek)

    /** Momentos de todo un horario con su actividad, para la vista semanal. */
    fun momentsForSchedule(scheduleId: Long): Flow<List<MomentWithActivity>> =
        db.momentDao().observeForSchedule(scheduleId)

    suspend fun findMoment(id: Long): Moment? = db.momentDao().byId(id)

    suspend fun createMoment(
        activityId: Long,
        dayOfWeek: Int,
        startMin: Int,
        endMin: Int,
        description: String?,
        tags: List<String>,
        customFields: Map<String, String>,
    ): Long {
        val now = System.currentTimeMillis()
        return db.momentDao().insert(
            Moment(
                activityId = activityId,
                dayOfWeek = dayOfWeek,
                startMin = startMin,
                endMin = endMin,
                description = description,
                tags = tags,
                customFields = customFields,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun updateMoment(entity: Moment) =
        db.momentDao().update(entity.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteMoment(id: Long) = db.momentDao().deleteById(id)

    // ---------- Etiquetas globales ----------

    /** Todas las etiquetas usadas en cualquier horario/actividad/momento, sin duplicados. */
    suspend fun allTags(): List<String> = collectTags(
        schedules = db.scheduleDao().snapshotAll(),
        activities = db.activityDao().snapshotAll(),
        moments = db.momentDao().snapshotAll(),
    )

    /** Reemplaza `old` por `new` en todas las entidades que la usen. */
    suspend fun renameTag(old: String, new: String) {
        val diff = renameTagIn(
            schedules = db.scheduleDao().snapshotAll(),
            activities = db.activityDao().snapshotAll(),
            moments = db.momentDao().snapshotAll(),
            old = old, new = new,
        )
        if (diff.schedules.isNotEmpty()) db.scheduleDao().updateAll(diff.schedules)
        if (diff.activities.isNotEmpty()) db.activityDao().updateAll(diff.activities)
        if (diff.moments.isNotEmpty()) db.momentDao().updateAll(diff.moments)
    }

    /** Elimina `tag` de todas las entidades que la usen. */
    suspend fun removeTag(tag: String) {
        val diff = removeTagFrom(
            schedules = db.scheduleDao().snapshotAll(),
            activities = db.activityDao().snapshotAll(),
            moments = db.momentDao().snapshotAll(),
            tag = tag,
        )
        if (diff.schedules.isNotEmpty()) db.scheduleDao().updateAll(diff.schedules)
        if (diff.activities.isNotEmpty()) db.activityDao().updateAll(diff.activities)
        if (diff.moments.isNotEmpty()) db.momentDao().updateAll(diff.moments)
    }

    // ---------- Backup / wipe ----------

    suspend fun wipeAll() {
        db.momentDao().deleteAll()
        db.activityDao().deleteAll()
        db.scheduleDao().deleteAll()
    }

    suspend fun snapshotSchedules(): List<Schedule> = db.scheduleDao().snapshotAll()
    suspend fun snapshotActivities(): List<ScheduledActivity> = db.activityDao().snapshotAll()
    suspend fun snapshotMoments(): List<Moment> = db.momentDao().snapshotAll()

    suspend fun insertSchedulesRaw(list: List<Schedule>) = db.scheduleDao().insertAll(list)
    suspend fun insertActivitiesRaw(list: List<ScheduledActivity>) = db.activityDao().insertAll(list)
    suspend fun insertMomentsRaw(list: List<Moment>) = db.momentDao().insertAll(list)

    /**
     * Añade un bloque de datos **sin tocar lo que ya existe**, reasignando
     * IDs: los archivos compartidos traen los ids del dispositivo de origen
     * y reutilizarlos chocaría (o peor, `REPLACE` pisaría) con filas locales.
     * Cada entidad se inserta con `id = 0` para que SQLite genere una nueva y
     * se rehacen las relaciones schedule -> actividad -> momento con el mapa
     * de traducción. Todo va en una transacción: si algo falla no queda el
     * horario a medias.
     *
     * Se conservan `createdAt`/`updatedAt` del archivo para no perder la
     * antigüedad real de los datos.
     *
     * @return número de filas creadas de cada tipo.
     */
    suspend fun mergeBackup(
        schedules: List<Schedule>,
        activities: List<ScheduledActivity>,
        moments: List<Moment>,
    ): MergeCounts = db.withTransaction {
        val scheduleMap = HashMap<Long, Long>(schedules.size)
        schedules.forEach { s ->
            scheduleMap[s.id] = db.scheduleDao().insert(s.copy(id = 0L))
        }
        var addedActivities = 0
        val activityMap = HashMap<Long, Long>(activities.size)
        activities.forEach { a ->
            // deserialize() garantiza que el padre está en el mismo payload.
            val newScheduleId = scheduleMap.getValue(a.scheduleId)
            activityMap[a.id] = db.activityDao().insert(a.copy(id = 0L, scheduleId = newScheduleId))
            addedActivities++
        }
        var addedMoments = 0
        moments.forEach { m ->
            val newActivityId = activityMap[m.activityId] ?: return@forEach
            db.momentDao().insert(m.copy(id = 0L, activityId = newActivityId))
            addedMoments++
        }
        MergeCounts(schedules = scheduleMap.size, activities = addedActivities, moments = addedMoments)
    }

    /** Filas creadas por [mergeBackup]. */
    data class MergeCounts(val schedules: Int, val activities: Int, val moments: Int)
}
