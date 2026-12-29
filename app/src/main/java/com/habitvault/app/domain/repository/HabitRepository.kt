package com.habitvault.app.domain.repository

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import kotlinx.coroutines.flow.Flow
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
