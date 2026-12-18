package io.github.pantor400.mysched.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.pantor400.mysched.data.entity.Schedule
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {

    @Query("SELECT * FROM schedules ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<Schedule>>

    @Query("SELECT * FROM schedules")
    suspend fun snapshotAll(): List<Schedule>

    @Query("SELECT * FROM schedules WHERE id = :id")
    fun observeById(id: Long): Flow<Schedule?>

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun byId(id: Long): Schedule?

    @Insert
    suspend fun insert(entity: Schedule): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<Schedule>)

    @Update
    suspend fun update(entity: Schedule)

    @Update
    suspend fun updateAll(entities: List<Schedule>)

    @Delete
    suspend fun delete(entity: Schedule)

    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM schedules")
    suspend fun deleteAll()

    @Query("UPDATE schedules SET name = :name, updatedAt = :ts WHERE id = :id")
    suspend fun rename(id: Long, name: String, ts: Long)
}
