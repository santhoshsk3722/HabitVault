package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitWithCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Query(
        """
        SELECT h.*, c.name AS category_name, r.name AS routine_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        LEFT JOIN habit_routines r ON r.id = h.routine_id
        WHERE h.is_archived = 0
        ORDER BY h.routine_sort_order ASC, h.created_at_epoch_millis DESC, h.id DESC
        """
    )
    fun observeActiveHabitsWithCategory(): Flow<List<HabitWithCategory>>

    @Query(
        """
        SELECT h.*, c.name AS category_name, r.name AS routine_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        LEFT JOIN habit_routines r ON r.id = h.routine_id
        ORDER BY h.is_archived ASC, h.routine_sort_order ASC, h.created_at_epoch_millis DESC, h.id DESC
        """
    )
    fun observeAllHabitsWithCategory(): Flow<List<HabitWithCategory>>

    @Query(
        """
        SELECT h.*, c.name AS category_name, r.name AS routine_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        LEFT JOIN habit_routines r ON r.id = h.routine_id
        WHERE h.id = :habitId
        LIMIT 1
        """
    )
    fun observeHabitWithCategoryById(habitId: Long): Flow<HabitWithCategory?>

    @Query("SELECT * FROM habits ORDER BY id ASC")
    suspend fun getAllHabits(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineHabits(): List<HabitEntity>

    @Query("SELECT COUNT(*) FROM habits WHERE is_demo = 1")
    suspend fun countDemoHabits(): Int

    @Query("DELETE FROM habits WHERE is_demo = 1")
    suspend fun deleteDemoHabits(): Int

    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    suspend fun getById(habitId: Long): HabitEntity?

    @Query(
        """
        SELECT * FROM habits
        WHERE is_archived = 0 AND (
            (:routineId IS NULL AND routine_id IS NULL) OR
            routine_id = :routineId
        )
        ORDER BY routine_sort_order ASC, created_at_epoch_millis DESC, id DESC
        """
    )
    suspend fun getActiveHabitsInRoutine(routineId: Long?): List<HabitEntity>

    @Query(
        """
        SELECT COALESCE(MAX(routine_sort_order), -1) + 1 FROM habits
        WHERE (:routineId IS NULL AND routine_id IS NULL) OR routine_id = :routineId
        """
    )
    suspend fun getNextRoutineSortOrder(routineId: Long?): Int

    @Query(
        "UPDATE habits SET routine_id = :routineId, routine_sort_order = :routineSortOrder WHERE id = :habitId"
    )
    suspend fun updateRoutineAssignment(habitId: Long, routineId: Long?, routineSortOrder: Int): Int

    @Query("UPDATE habits SET routine_sort_order = :routineSortOrder WHERE id = :habitId")
    suspend fun updateRoutineSortOrder(habitId: Long, routineSortOrder: Int): Int

    @Query("UPDATE habits SET routine_id = NULL WHERE routine_id = :routineId")
    suspend fun unassignAllFromRoutine(routineId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(habit: HabitEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(habits: List<HabitEntity>)

    @Update
    suspend fun update(habit: HabitEntity): Int

    @Query("UPDATE habits SET is_archived = :isArchived WHERE id = :habitId")
    suspend fun setArchived(habitId: Long, isArchived: Boolean): Int

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteById(habitId: Long): Int

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}
