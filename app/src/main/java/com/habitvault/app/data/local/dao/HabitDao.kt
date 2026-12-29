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
        SELECT h.*, c.name AS category_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        WHERE h.is_archived = 0
        ORDER BY h.created_at_epoch_millis DESC, h.id DESC
        """
    )
    fun observeActiveHabitsWithCategory(): Flow<List<HabitWithCategory>>

    @Query(
        """
        SELECT h.*, c.name AS category_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        ORDER BY h.is_archived ASC, h.created_at_epoch_millis DESC, h.id DESC
        """
    )
    fun observeAllHabitsWithCategory(): Flow<List<HabitWithCategory>>

    @Query(
        """
        SELECT h.*, c.name AS category_name
        FROM habits h
        INNER JOIN habit_categories c ON c.id = h.category_id
        WHERE h.id = :habitId
        LIMIT 1
        """
    )
    fun observeHabitWithCategoryById(habitId: Long): Flow<HabitWithCategory?>

    @Query("SELECT * FROM habits ORDER BY id ASC")
    suspend fun getAllHabits(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    suspend fun getById(habitId: Long): HabitEntity?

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
