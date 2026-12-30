package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitCompletionLogDao {
    @Query("SELECT * FROM habit_completion_logs ORDER BY date_epoch_day DESC")
    fun observeAllLogs(): Flow<List<HabitCompletionLogEntity>>

    @Query("SELECT * FROM habit_completion_logs ORDER BY id ASC")
    suspend fun getAllLogs(): List<HabitCompletionLogEntity>

    @Query(
        """
        SELECT l.* FROM habit_completion_logs l
        INNER JOIN habits h ON h.id = l.habit_id
        WHERE h.is_demo = 0
        ORDER BY l.id ASC
        """
    )
    suspend fun getGenuineLogs(): List<HabitCompletionLogEntity>

    @Query(
        """
        SELECT COUNT(*) FROM habit_completion_logs l
        INNER JOIN habits h ON h.id = l.habit_id
        WHERE h.is_demo = 1
        """
    )
    suspend fun countDemoLogs(): Int

    @Query("SELECT * FROM habit_completion_logs WHERE habit_id = :habitId ORDER BY date_epoch_day DESC")
    fun observeLogsForHabit(habitId: Long): Flow<List<HabitCompletionLogEntity>>

    @Query("SELECT * FROM habit_completion_logs WHERE habit_id = :habitId ORDER BY date_epoch_day DESC")
    suspend fun getLogsForHabit(habitId: Long): List<HabitCompletionLogEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM habit_completion_logs WHERE habit_id = :habitId AND date_epoch_day = :dateEpochDay)"
    )
    suspend fun exists(habitId: Long, dateEpochDay: Long): Boolean

    /**
     * Inserts a completion log. Returns -1L if a log already exists for (habit_id, date_epoch_day).
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicate(log: HabitCompletionLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(logs: List<HabitCompletionLogEntity>)

    @Query(
        "DELETE FROM habit_completion_logs WHERE habit_id = :habitId AND date_epoch_day = :dateEpochDay"
    )
    suspend fun deleteForHabitAndDate(habitId: Long, dateEpochDay: Long): Int

    @Query("DELETE FROM habit_completion_logs")
    suspend fun deleteAll()
}
