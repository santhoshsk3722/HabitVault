package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.data.local.entity.HabitRoutineWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitRoutineDao {
    @Query("SELECT * FROM habit_routines ORDER BY sort_order ASC, name ASC")
    fun observeAllRoutines(): Flow<List<HabitRoutineEntity>>

    @Query(
        """
        SELECT r.*, COUNT(CASE WHEN h.is_archived = 0 THEN 1 END) AS habit_count
        FROM habit_routines r
        LEFT JOIN habits h ON h.routine_id = r.id
        GROUP BY r.id
        ORDER BY r.sort_order ASC, r.name ASC
        """
    )
    fun observeRoutinesWithHabitCount(): Flow<List<HabitRoutineWithCount>>

    @Query("SELECT * FROM habit_routines ORDER BY sort_order ASC, name ASC")
    suspend fun getAllRoutines(): List<HabitRoutineEntity>

    @Query("SELECT * FROM habit_routines WHERE is_demo = 0 ORDER BY sort_order ASC, name ASC")
    suspend fun getGenuineRoutines(): List<HabitRoutineEntity>

    @Query("SELECT COUNT(*) FROM habit_routines WHERE is_demo = 1")
    suspend fun countDemoRoutines(): Int

    @Query("DELETE FROM habit_routines WHERE is_demo = 1")
    suspend fun deleteDemoRoutines(): Int

    @Query("SELECT * FROM habit_routines WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): HabitRoutineEntity?

    @Query("SELECT * FROM habit_routines WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByNameIgnoringCase(name: String): HabitRoutineEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM habit_routines")
    suspend fun getNextSortOrder(): Int

    @Query("SELECT COUNT(*) FROM habits WHERE routine_id = :routineId")
    suspend fun countHabitsInRoutine(routineId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(routine: HabitRoutineEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(routines: List<HabitRoutineEntity>)

    @Update
    suspend fun update(routine: HabitRoutineEntity): Int

    @Update
    suspend fun updateAll(routines: List<HabitRoutineEntity>)

    @Query("DELETE FROM habit_routines WHERE id = :routineId")
    suspend fun deleteById(routineId: Long): Int

    @Query("DELETE FROM habit_routines")
    suspend fun deleteAll()
}
