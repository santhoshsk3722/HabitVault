package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitProgressEntryDao {
    @Query("SELECT * FROM habit_progress_entries ORDER BY date_epoch_day DESC, created_at_epoch_millis DESC, id DESC")
    fun observeAllEntries(): Flow<List<HabitProgressEntryEntity>>

    @Query(
        "SELECT * FROM habit_progress_entries WHERE habit_id = :habitId AND date_epoch_day = :dateEpochDay ORDER BY created_at_epoch_millis DESC, id DESC"
    )
    fun observeEntriesForHabitOnDate(habitId: Long, dateEpochDay: Long): Flow<List<HabitProgressEntryEntity>>

    @Query("SELECT * FROM habit_progress_entries ORDER BY id ASC")
    suspend fun getAllEntries(): List<HabitProgressEntryEntity>

    @Query(
        """
        SELECT e.* FROM habit_progress_entries e
        INNER JOIN habits h ON h.id = e.habit_id
        WHERE h.is_demo = 0
        ORDER BY e.id ASC
        """
    )
    suspend fun getGenuineEntries(): List<HabitProgressEntryEntity>

    @Query(
        """
        SELECT COUNT(*) FROM habit_progress_entries e
        INNER JOIN habits h ON h.id = e.habit_id
        WHERE h.is_demo = 1
        """
    )
    suspend fun countDemoEntries(): Int

    @Query("SELECT * FROM habit_progress_entries WHERE id = :entryId LIMIT 1")
    suspend fun getById(entryId: Long): HabitProgressEntryEntity?

    @Query("SELECT COALESCE(SUM(value_scaled), 0) FROM habit_progress_entries WHERE habit_id = :habitId AND date_epoch_day = :dateEpochDay")
    suspend fun sumScaledValueForDate(habitId: Long, dateEpochDay: Long): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: HabitProgressEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(entries: List<HabitProgressEntryEntity>)

    @Update
    suspend fun update(entry: HabitProgressEntryEntity): Int

    @Query("DELETE FROM habit_progress_entries WHERE id = :entryId")
    suspend fun deleteById(entryId: Long): Int

    @Query("DELETE FROM habit_progress_entries")
    suspend fun deleteAll()
}
