package io.github.pantor400.mysched.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import io.github.pantor400.mysched.data.dao.ActivityDao
import io.github.pantor400.mysched.data.dao.MomentDao
import io.github.pantor400.mysched.data.dao.ScheduleDao
import io.github.pantor400.mysched.data.entity.Moment
import io.github.pantor400.mysched.data.entity.Schedule
import io.github.pantor400.mysched.data.entity.ScheduledActivity

@Database(
    entities = [Schedule::class, ScheduledActivity::class, Moment::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(RoomConverters::class)
abstract class ScheduleDatabase : RoomDatabase() {

    abstract fun scheduleDao(): ScheduleDao
    abstract fun activityDao(): ActivityDao
    abstract fun momentDao(): MomentDao

    companion object {
        private const val NAME = "mysched.db"

        @Volatile
        private var INSTANCE: ScheduleDatabase? = null

        fun get(context: Context): ScheduleDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScheduleDatabase::class.java,
                    NAME,
                )
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
