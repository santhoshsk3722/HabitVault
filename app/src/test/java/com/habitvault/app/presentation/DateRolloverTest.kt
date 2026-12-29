package com.habitvault.app.presentation

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.presentation.dashboard.DashboardViewModel
import com.habitvault.app.presentation.habits.HabitsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

private class FakeCurrentDateProvider(initial: LocalDate) : CurrentDateProvider {
    val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

private class FakeHabitRepository(
    habits: List<Habit>,
    logs: List<HabitCompletionLog>
) : HabitRepository {
    private val habitsFlow = MutableStateFlow(habits)
    private val logsFlow = MutableStateFlow(logs)

    override fun observeActiveHabits(): Flow<List<Habit>> = habitsFlow
    override fun observeHabitById(habitId: Long): Flow<Habit?> = flowOf(null)
    override fun observeCategories(): Flow<List<HabitCategory>> = flowOf(emptyList())
    override fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>> = logsFlow
    override suspend fun getActiveHabitsSnapshot(): List<Habit> = habitsFlow.value
    override suspend fun getHabitById(habitId: Long): Habit? = null
    override suspend fun isHabitCompletedOnDate(habitId: Long, date: LocalDate): Boolean = false
    override suspend fun createHabit(draft: HabitDraft): Long = 1L
    override suspend fun updateHabit(habitId: Long, draft: HabitDraft) = Unit
    override suspend fun deleteHabit(habitId: Long) = Unit
    override suspend fun createCategory(draft: HabitCategoryDraft): Long = 1L
    override suspend fun updateCategory(categoryId: Long, draft: HabitCategoryDraft) = Unit
    override suspend fun reorderCategories(orderedCategoryIds: List<Long>) = Unit
    override suspend fun deleteCategoryIfUnused(categoryId: Long): CategoryDeleteOutcome =
        CategoryDeleteOutcome.Deleted
    override suspend fun findCategoryByNameIgnoringCase(name: String): HabitCategory? = null
    override suspend fun setHabitCompletion(habitId: Long, date: LocalDate, completed: Boolean): Boolean = false
    override suspend fun toggleHabitCompletion(habitId: Long, date: LocalDate): Boolean = false
}

@OptIn(ExperimentalCoroutinesApi::class)
class DateRolloverTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun dashboardAndHabitsViewModelsRollOverAutomaticallyAtMidnight() = runTest {
        val day1 = LocalDate.of(2026, 12, 29)
        val day2 = day1.plusDays(1)
        val dateProvider = FakeCurrentDateProvider(day1)

        val habit = Habit(
            id = 1L,
            name = "Walk",
            description = "",
            categoryId = 1L,
            categoryName = "Health",
            icon = HabitIcon.HEART,
            color = HabitColor.EMERALD,
            frequency = HabitFrequency(),
            reminderTime = null,
            startDate = day1,
            isArchived = false,
            createdAtEpochMillis = 0L
        )
        val logOnDay1 = HabitCompletionLog(id = 1L, habitId = 1L, date = day1, completedAtEpochMillis = 0L)
        val repo = FakeHabitRepository(listOf(habit), listOf(logOnDay1))

        val dashboardVm = DashboardViewModel(
            observeDashboardSummaryUseCase = ObserveDashboardSummaryUseCase(repo),
            toggleHabitCompletionUseCase = ToggleHabitCompletionUseCase(repo),
            currentDateProvider = dateProvider
        )
        val habitsVm = HabitsViewModel(
            observeHabitsWithProgressUseCase = ObserveHabitsWithProgressUseCase(repo),
            toggleHabitCompletionUseCase = ToggleHabitCompletionUseCase(repo),
            deleteHabitUseCase = DeleteHabitUseCase(repo),
            currentDateProvider = dateProvider
        )

        val dashJob = launch { dashboardVm.uiState.collect {} }
        val habitsJob = launch { habitsVm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(day1, dashboardVm.uiState.value.today)
        assertEquals(100, dashboardVm.uiState.value.summary.completionPercent)
        assertEquals(day1, habitsVm.uiState.value.selectedDate)

        // Simulate midnight rollover -> day2
        dateProvider.state.value = day2
        advanceUntilIdle()

        assertEquals(day2, dashboardVm.uiState.value.today)
        assertEquals(0, dashboardVm.uiState.value.summary.completionPercent)
        assertEquals(day2, habitsVm.uiState.value.today)
        assertEquals(day2, habitsVm.uiState.value.selectedDate)

        // User picks a historical date; subsequent rollover updates today without hijacking selection.
        habitsVm.selectDate(day1)
        val day3 = day2.plusDays(1)
        dateProvider.state.value = day3
        advanceUntilIdle()

        assertEquals(day3, habitsVm.uiState.value.today)
        assertEquals(day1, habitsVm.uiState.value.selectedDate)

        dashJob.cancel()
        habitsJob.cancel()
    }
}
