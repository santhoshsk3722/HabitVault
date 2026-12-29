package com.habitvault.app.domain

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.usecase.BuildWidgetSnapshotUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

private class StubWidgetHabitRepository(
    private val habits: List<Habit> = emptyList(),
    private val logs: List<HabitCompletionLog> = emptyList(),
    private val throwOnRead: Boolean = false
) : HabitRepository {
    override fun observeActiveHabits(): Flow<List<Habit>> = flowOf(habits.filter { !it.isArchived })
    override fun observeAllHabits(): Flow<List<Habit>> = flowOf(habits)
    override fun observeHabitById(habitId: Long): Flow<Habit?> = flowOf(habits.find { it.id == habitId })
    override fun observeCategories(): Flow<List<HabitCategory>> = flowOf(emptyList())
    override fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>> =
        if (throwOnRead) flow { throw IllegalStateException("DB corrupted") } else flowOf(logs)

    override suspend fun getActiveHabitsSnapshot(): List<Habit> {
        if (throwOnRead) throw IllegalStateException("DB unavailable")
        return habits.filter { !it.isArchived }
    }

    override suspend fun getHabitById(habitId: Long): Habit? = habits.find { it.id == habitId }
    override suspend fun isHabitCompletedOnDate(habitId: Long, date: LocalDate): Boolean =
        logs.any { it.habitId == habitId && it.date == date }

    override suspend fun createHabit(draft: HabitDraft): Long = 0L
    override suspend fun updateHabit(habitId: Long, draft: HabitDraft) = Unit
    override suspend fun setHabitArchived(habitId: Long, archived: Boolean) = Unit
    override suspend fun deleteHabit(habitId: Long) = Unit
    override suspend fun createCategory(draft: HabitCategoryDraft): Long = 0L
    override suspend fun updateCategory(categoryId: Long, draft: HabitCategoryDraft) = Unit
    override suspend fun reorderCategories(orderedCategoryIds: List<Long>) = Unit
    override suspend fun deleteCategoryIfUnused(categoryId: Long): CategoryDeleteOutcome =
        CategoryDeleteOutcome.Deleted

    override suspend fun findCategoryByNameIgnoringCase(name: String): HabitCategory? = null
    override suspend fun setHabitCompletion(habitId: Long, date: LocalDate, completed: Boolean): Boolean = false
    override suspend fun toggleHabitCompletion(habitId: Long, date: LocalDate): Boolean = false
}

class BuildWidgetSnapshotUseCaseTest {

    private fun habit(
        id: Long,
        name: String,
        startDate: LocalDate = LocalDate.of(2026, 3, 2), // Monday
        frequency: HabitFrequency = HabitFrequency(type = HabitFrequencyType.DAILY),
        isArchived: Boolean = false,
        categoryName: String = "Health"
    ): Habit = Habit(
        id = id,
        name = name,
        description = "",
        isArchived = isArchived,
        createdAtEpochMillis = 1_000L,
        categoryId = 1L,
        categoryName = categoryName,
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = frequency,
        reminderTime = null,
        startDate = startDate
    )

    private fun log(id: Long, habitId: Long, date: LocalDate): HabitCompletionLog =
        HabitCompletionLog(
            id = id,
            habitId = habitId,
            date = date,
            completedAtEpochMillis = 1_000L
        )

    @Test
    fun filtersArchivedFutureStartAndOffDayHabits() = runTest {
        val wednesday = LocalDate.of(2026, 3, 4)
        val habits = listOf(
            habit(1L, "Daily Walk"),
            habit(2L, "Archived Read", isArchived = true),
            habit(3L, "Future Run", startDate = wednesday.plusDays(1)),
            habit(
                4L,
                "Tue/Thu Gym",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
                )
            ),
            habit(
                5L,
                "Wed Yoga",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.WEDNESDAY)
                )
            )
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = habits))
        val snapshot = useCase(wednesday)

        assertNull(snapshot.errorMessage)
        assertEquals(listOf("Daily Walk", "Wed Yoga"), snapshot.habits.map { it.name })
        assertEquals(0, snapshot.completedCount)
        assertEquals(2, snapshot.totalCount)
        assertEquals(0, snapshot.completionPercent)
    }

    @Test
    fun offDayCompletionDoesNotInflatePercentage() = runTest {
        val wednesday = LocalDate.of(2026, 3, 4)
        val habits = listOf(
            habit(1L, "Daily Walk"),
            habit(
                2L,
                "Tue/Thu Gym",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
                )
            )
        )
        val logs = listOf(
            // Off-day completion for habit 2 (not scheduled on Wednesday)
            log(1L, 2L, wednesday)
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = habits, logs = logs))
        val snapshot = useCase(wednesday)

        assertEquals(listOf("Daily Walk"), snapshot.habits.map { it.name })
        assertEquals(0, snapshot.completedCount)
        assertEquals(1, snapshot.totalCount)
        assertEquals(0, snapshot.completionPercent)
    }

    @Test
    fun customWeeklyTracksCompletedThisWeekClampedToStartDateAndToday() = runTest {
        val thursday = LocalDate.of(2026, 3, 5) // Week: Mon Mar 2 .. Sun Mar 8
        val tuesdayStart = LocalDate.of(2026, 3, 3)
        val weeklyHabit = habit(
            id = 10L,
            name = "Deep Work",
            startDate = tuesdayStart,
            frequency = HabitFrequency(
                type = HabitFrequencyType.CUSTOM_WEEKLY,
                weeklyTargetCount = 3
            ),
            categoryName = "Focus"
        )
        val logs = listOf(
            log(1L, 10L, LocalDate.of(2026, 3, 1)), // Prior week (excluded)
            log(2L, 10L, LocalDate.of(2026, 3, 2)), // Before start date (excluded)
            log(3L, 10L, LocalDate.of(2026, 3, 3)), // Tue (counted)
            log(4L, 10L, LocalDate.of(2026, 3, 5)), // Thu / today (counted)
            log(5L, 10L, LocalDate.of(2026, 3, 6))  // Future date relative to Thu (excluded)
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = listOf(weeklyHabit), logs = logs))
        val snapshot = useCase(thursday)

        assertEquals(1, snapshot.habits.size)
        val item = snapshot.habits.single()
        assertEquals(HabitFrequencyType.CUSTOM_WEEKLY, item.frequencyType)
        assertEquals(2, item.completedThisWeek)
        assertEquals(3, item.weeklyTargetCount)
        assertTrue(item.isCompletedToday)
        assertEquals(1, snapshot.completedCount)
        assertEquals(1, snapshot.totalCount)
        assertEquals(100, snapshot.completionPercent)
    }

    @Test
    fun sortsIncompleteBeforeCompletedScheduledBeforeWeeklyThenAlphabetically() = runTest {
        val date = LocalDate.of(2026, 3, 4)
        val habits = listOf(
            habit(1L, "Zeta Daily"),
            habit(2L, "Alpha Weekly", frequency = HabitFrequency(HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)),
            habit(3L, "Beta Daily"),
            habit(4L, "Done Daily"),
            habit(5L, "Done Weekly", frequency = HabitFrequency(HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 2))
        )
        val logs = listOf(
            log(1L, 4L, date),
            log(2L, 5L, date)
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = habits, logs = logs))
        val snapshot = useCase(date)

        assertEquals(
            listOf("Beta Daily", "Zeta Daily", "Alpha Weekly", "Done Daily", "Done Weekly"),
            snapshot.habits.map { it.name }
        )
        assertEquals(2, snapshot.completedCount)
        assertEquals(5, snapshot.totalCount)
        assertEquals(40, snapshot.completionPercent)
    }

    @Test
    fun emptyScheduleReturnsZeroPercentAndNoError() = runTest {
        val sunday = LocalDate.of(2026, 3, 8)
        val weekdayOnly = habit(
            id = 1L,
            name = "Work Study",
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
            )
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = listOf(weekdayOnly)))
        val snapshot = useCase(sunday)

        assertNull(snapshot.errorMessage)
        assertTrue(snapshot.habits.isEmpty())
        assertEquals(0, snapshot.completedCount)
        assertEquals(0, snapshot.totalCount)
        assertEquals(0, snapshot.completionPercent)
    }

    @Test
    fun dateRolloverUpdatesSnapshotForNewDay() = runTest {
        val wednesday = LocalDate.of(2026, 3, 4)
        val thursday = LocalDate.of(2026, 3, 5)
        val habits = listOf(
            habit(1L, "Daily Walk"),
            habit(
                2L,
                "Wed Only",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.WEDNESDAY)
                )
            ),
            habit(
                3L,
                "Thu Only",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.THURSDAY)
                )
            )
        )
        val logs = listOf(
            log(1L, 1L, wednesday),
            log(2L, 2L, wednesday)
        )

        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(habits = habits, logs = logs))
        val wedSnapshot = useCase(wednesday)
        val thuSnapshot = useCase(thursday)

        assertEquals(100, wedSnapshot.completionPercent)
        assertEquals(2, wedSnapshot.completedCount)
        assertEquals(2, wedSnapshot.totalCount)
        assertEquals(setOf("Daily Walk", "Wed Only"), wedSnapshot.habits.map { it.name }.toSet())

        assertEquals(0, thuSnapshot.completionPercent)
        assertEquals(0, thuSnapshot.completedCount)
        assertEquals(2, thuSnapshot.totalCount)
        assertEquals(setOf("Daily Walk", "Thu Only"), thuSnapshot.habits.map { it.name }.toSet())
    }

    @Test
    fun repositoryFailureReturnsSafeErrorSnapshot() = runTest {
        val date = LocalDate.of(2026, 3, 4)
        val useCase = BuildWidgetSnapshotUseCase(StubWidgetHabitRepository(throwOnRead = true))
        val snapshot = useCase(date)

        assertNotNull(snapshot.errorMessage)
        assertTrue(snapshot.habits.isEmpty())
        assertEquals(0, snapshot.completedCount)
        assertEquals(0, snapshot.totalCount)
        assertEquals(0, snapshot.completionPercent)
    }
}
