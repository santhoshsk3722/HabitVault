package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCategoryWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitCategoryDao {
    @Query("SELECT * FROM habit_categories ORDER BY sort_order ASC, name ASC")
    fun observeAllCategories(): Flow<List<HabitCategoryEntity>>

    @Query(
        """
        SELECT c.*, COUNT(h.id) AS habit_count
        FROM habit_categories c
        LEFT JOIN habits h ON h.category_id = c.id
        GROUP BY c.id
        ORDER BY c.sort_order ASC, c.name ASC
        """
    )
    fun observeCategoriesWithHabitCount(): Flow<List<HabitCategoryWithCount>>

    @Query("SELECT * FROM habit_categories ORDER BY sort_order ASC, name ASC")
    suspend fun getAllCategories(): List<HabitCategoryEntity>

    @Query("SELECT * FROM habit_categories WHERE is_demo = 0 ORDER BY sort_order ASC, name ASC")
    suspend fun getGenuineCategories(): List<HabitCategoryEntity>

    @Query("SELECT COUNT(*) FROM habit_categories WHERE is_demo = 1")
    suspend fun countDemoCategories(): Int

    @Query(
        """
        DELETE FROM habit_categories
        WHERE is_demo = 1 AND id NOT IN (SELECT DISTINCT category_id FROM habits)
        """
    )
    suspend fun deleteUnusedDemoCategories(): Int

    @Query("SELECT * FROM habit_categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): HabitCategoryEntity?

    @Query("SELECT * FROM habit_categories WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByNameIgnoringCase(name: String): HabitCategoryEntity?

    @Query("SELECT COUNT(*) FROM habits WHERE category_id = :categoryId")
    suspend fun countHabitsUsingCategory(categoryId: Long): Int

    @Query("SELECT COUNT(*) FROM habit_categories")
    suspend fun countCategories(): Int

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM habit_categories")
    suspend fun getNextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: HabitCategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<HabitCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(categories: List<HabitCategoryEntity>)

    @Update
    suspend fun update(category: HabitCategoryEntity): Int

    @Update
    suspend fun updateAll(categories: List<HabitCategoryEntity>)

    @Query("DELETE FROM habit_categories WHERE id = :categoryId")
    suspend fun deleteById(categoryId: Long): Int

    @Query("DELETE FROM habit_categories")
    suspend fun deleteAll()
}
