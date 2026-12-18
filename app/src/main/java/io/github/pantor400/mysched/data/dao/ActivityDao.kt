package io.github.pantor400.mysched.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.pantor400.mysched.data.entity.ScheduledActivity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {

    @Query("SELECT * FROM scheduled_activities WHERE scheduleId = :scheduleId ORDER BY name COLLATE NOCASE ASC")
    fun observeForSchedule(scheduleId: Long): Flow<List<ScheduledActivity>>

    @Query("SELECT * FROM scheduled_activities ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ScheduledActivity>>

    @Query("SELECT * FROM scheduled_activities")
    suspend fun snapshotAll(): List<ScheduledActivity>

    @Query("SELECT * FROM scheduled_activities WHERE id = :id")
    fun observeById(id: Long): Flow<ScheduledActivity?>

    @Query("SELECT * FROM scheduled_activities WHERE id = :id")
    suspend fun byId(id: Long): ScheduledActivity?

    @Query("SELECT COUNT(*) FROM scheduled_activities WHERE scheduleId = :scheduleId")
    suspend fun countForSchedule(scheduleId: Long): Int

    @Insert
    suspend fun insert(entity: ScheduledActivity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ScheduledActivity>)

    @Update
    suspend fun update(entity: ScheduledActivity)

    @Update
    suspend fun updateAll(entities: List<ScheduledActivity>)

    @Delete
    suspend fun delete(entity: ScheduledActivity)

    @Query("DELETE FROM scheduled_activities WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_activities")
    suspend fun deleteAll()

    @Query("UPDATE scheduled_activities SET name = :name, updatedAt = :ts WHERE id = :id")
    suspend fun rename(id: Long, name: String, ts: Long)
}
