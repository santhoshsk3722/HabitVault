package com.habitvault.app.domain.repository

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitRoutineDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

sealed interface CategoryDeleteOutcome {
    data object Deleted : CategoryDeleteOutcome
    data class InUse(val habitCount: Int) : CategoryDeleteOutcome
    data object LastCategory : CategoryDeleteOutcome
    data object NotFound : CategoryDeleteOutcome
}

interface HabitRepository {
    fun observeActiveHabits(): Flow<List<Habit>>
    fun observeAllHabits(): Flow<List<Habit>> = observeActiveHabits()
    fun observeHabitById(habitId: Long): Flow<Habit?>
    fun observeCategories(): Flow<List<HabitCategory>>
    fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>>

    suspend fun getActiveHabitsSnapshot(): List<Habit>
    suspend fun getHabitById(habitId: Long): Habit?
    suspend fun isHabitCompletedOnDate(habitId: Long, date: LocalDate): Boolean

    suspend fun createHabit(draft: HabitDraft): Long
    suspend fun updateHabit(habitId: Long, draft: HabitDraft)
    suspend fun setHabitArchived(habitId: Long, archived: Boolean) = Unit
    suspend fun deleteHabit(habitId: Long)

    suspend fun createCategory(draft: HabitCategoryDraft): Long
    suspend fun updateCategory(categoryId: Long, draft: HabitCategoryDraft)
    suspend fun reorderCategories(orderedCategoryIds: List<Long>)
    suspend fun deleteCategoryIfUnused(categoryId: Long): CategoryDeleteOutcome
    suspend fun findCategoryByNameIgnoringCase(name: String): HabitCategory?

    fun observeRoutines(): Flow<List<HabitRoutine>> = flowOf(emptyList())
    suspend fun getRoutineById(routineId: Long): HabitRoutine? = null
    suspend fun findRoutineByNameIgnoringCase(name: String): HabitRoutine? = null
    suspend fun createRoutine(draft: HabitRoutineDraft): Long = 0L
    suspend fun updateRoutine(routineId: Long, draft: HabitRoutineDraft) = Unit
    suspend fun deleteRoutineSafely(routineId: Long): Boolean = false
    suspend fun reorderRoutines(orderedRoutineIds: List<Long>) = Unit
    suspend fun assignHabitToRoutine(habitId: Long, routineId: Long?) = Unit
    suspend fun reorderHabitsInRoutine(routineId: Long?, orderedHabitIds: List<Long>) = Unit
    suspend fun completeEligibleHabitsInRoutine(routineId: Long?, date: LocalDate): List<Long> = emptyList()

    fun observeAllProgressEntries(): Flow<List<HabitProgressEntry>> = flowOf(emptyList())
    fun observeProgressEntriesForHabitOnDate(habitId: Long, date: LocalDate): Flow<List<HabitProgressEntry>> = flowOf(emptyList())
    /**
     * Adds a progress entry and atomically synchronizes [habit_completion_logs] if target is met.
     * Returns pair of `(entryId, newlyCompletedTodayOrDate)`.
     */
    suspend fun addProgressEntry(habitId: Long, date: LocalDate, valueScaled: Long, note: String = ""): Pair<Long, Boolean> = -1L to false
    suspend fun updateProgressEntry(entryId: Long, valueScaled: Long, note: String): Boolean = false
    suspend fun deleteProgressEntry(entryId: Long): Boolean = false

    /**
     * Marks a habit complete or incomplete for [date].
     * Duplicate completion calls are ignored cleanly.
     * Returns true if the database state changed, false if it was already in the requested state.
     */
    suspend fun setHabitCompletion(habitId: Long, date: LocalDate, completed: Boolean): Boolean

    /**
     * Atomically toggles completion for [habitId] on [date].
     * Returns true if the habit is now completed, false if it is now incomplete.
     */
    suspend fun toggleHabitCompletion(habitId: Long, date: LocalDate): Boolean
}
