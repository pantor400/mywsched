package io.github.pantor400.mysched.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.projection.MomentWithActivity
import kotlinx.coroutines.flow.Flow

@Dao
interface MomentDao {

    @Query("SELECT * FROM moments WHERE activityId = :activityId ORDER BY dayOfWeek ASC, startMin ASC")
    fun observeForActivity(activityId: Long): Flow<List<Moment>>

    @Query("SELECT * FROM moments WHERE activityId = :activityId ORDER BY dayOfWeek ASC, startMin ASC")
    suspend fun snapshotForActivity(activityId: Long): List<Moment>

    @Query("SELECT * FROM moments")
    suspend fun snapshotAll(): List<Moment>

    /** Todos los momentos; lo observa el programador de alarmas para reprogramar. */
    @Query("SELECT * FROM moments")
    fun observeAll(): Flow<List<Moment>>

    @Query("SELECT * FROM moments WHERE id = :id")
    suspend fun byId(id: Long): Moment?

    @Query("SELECT COUNT(*) FROM moments WHERE activityId = :activityId")
    suspend fun countForActivity(activityId: Long): Int

    /** Todos los momentos del día dado, uniendo su actividad padre (para saber horario). */
    @Transaction
    @Query(
        """
        SELECT m.* FROM moments m
        INNER JOIN scheduled_activities a ON a.id = m.activityId
        WHERE m.dayOfWeek = :dayOfWeek
        ORDER BY m.startMin ASC, a.name COLLATE NOCASE ASC
        """
    )
    fun observeForDay(dayOfWeek: Int): Flow<List<MomentWithActivity>>

    /** Todos los momentos de un horario (uniendo su actividad) para la vista semanal. */
    @Transaction
    @Query(
        """
        SELECT m.* FROM moments m
        INNER JOIN scheduled_activities a ON a.id = m.activityId
        WHERE a.scheduleId = :scheduleId
        ORDER BY m.dayOfWeek ASC, m.startMin ASC, a.name COLLATE NOCASE ASC
        """
    )
    fun observeForSchedule(scheduleId: Long): Flow<List<MomentWithActivity>>

    @Insert
    suspend fun insert(entity: Moment): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<Moment>)

    @Update
    suspend fun update(entity: Moment)

    @Update
    suspend fun updateAll(entities: List<Moment>)

    @Delete
    suspend fun delete(entity: Moment)

    @Query("DELETE FROM moments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM moments")
    suspend fun deleteAll()
}
