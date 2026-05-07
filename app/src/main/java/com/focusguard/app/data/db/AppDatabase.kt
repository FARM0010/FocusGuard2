package com.focusguard.app.data.db

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusguard.app.data.model.DailyStat
import com.focusguard.app.data.model.LockMode
import com.focusguard.app.data.model.Schedule
import kotlinx.coroutines.flow.Flow

// Type Converter สำหรับ LockMode enum
class Converters {
    @TypeConverter
    fun fromLockMode(mode: LockMode): String = mode.name
    @TypeConverter
    fun toLockMode(value: String): LockMode = LockMode.valueOf(value)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY startHour, startMinute")
    fun getAllFlow(): Flow<List<Schedule>>

    @Query("SELECT * FROM schedules WHERE isEnabled = 1")
    suspend fun getActive(): List<Schedule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(schedule: Schedule): Long

    @Update
    suspend fun update(schedule: Schedule)

    @Delete
    suspend fun delete(schedule: Schedule)

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun getById(id: Int): Schedule?
}

@Dao
interface DailyStatDao {
    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT 14")
    fun getLast14Days(): Flow<List<DailyStat>>

    @Query("SELECT * FROM daily_stats WHERE date = :date")
    suspend fun getByDate(date: String): DailyStat?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNotExists(stat: DailyStat)

    @Query("UPDATE daily_stats SET focusMinutes = focusMinutes + :mins WHERE date = :date")
    suspend fun addFocusMinutes(date: String, mins: Int)

    @Query("UPDATE daily_stats SET lockCount = lockCount + 1 WHERE date = :date")
    suspend fun addLock(date: String)

    @Query("UPDATE daily_stats SET breakCount = breakCount + 1 WHERE date = :date")
    suspend fun addBreak(date: String)
}

@Database(
    entities = [Schedule::class, DailyStat::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun dailyStatDao(): DailyStatDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "fg_db")
                .fallbackToDestructiveMigration()
                .build()
                .also { INSTANCE = it }
        }
    }
}
