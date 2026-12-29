package com.habitvault.app.presentation

import com.habitvault.app.domain.model.AnalyticsPeriodType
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
import com.habitvault.app.domain.usecase.ObserveAnalyticsUseCase
import com.habitvault.app.presentation.analytics.AnalyticsViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

private class TestDateProvider(initial: LocalDate) : CurrentDateProvider {
    val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

private class TestAnalyticsRepository(
    habits: List<Habit>,
    logs: List<HabitCompletionLog>
) : HabitRepository {
    private val allHabits = MutableStateFlow(habits)
    private val allLogs = MutableStateFlow(logs)

    override fun observeActiveHabits(): Flow<List<Habit>> =
        MutableStateFlow(allHabits.value.filter { !it.isArchived })

    override fun observeAllHabits(): Flow<List<Habit>> = allHabits
    override fun observeHabitById(habitId: Long): Flow<Habit?> = flowOf(null)
    override fun observeCategories(): Flow<List<HabitCategory>> = flowOf(emptyList())
    override fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>> = allLogs
    override suspend fun getActiveHabitsSnapshot(): List<Habit> = allHabits.value.filter { !it.isArchived }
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
class AnalyticsViewModelTest {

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
    fun periodNavigationPreventsFuturePeriodsAndFollowsDateRollover() = runTest {
        val today = LocalDate.of(2026, 12, 29) // Tue, week Dec 28 - Jan 3
        val dateProvider = TestDateProvider(today)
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
            startDate = LocalDate.of(2026, 12, 1),
            isArchived = false,
            createdAtEpochMillis = 0L
        )
        val repo = TestAnalyticsRepository(
            habits = listOf(habit),
            logs = listOf(HabitCompletionLog(1L, 1L, today, 0L))
        )

        val vm = AnalyticsViewModel(
            observeAnalyticsUseCase = ObserveAnalyticsUseCase(repo),
            currentDateProvider = dateProvider
        )
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertFalse(vm.uiState.value.canGoNext)
        assertEquals(LocalDate.of(2026, 12, 28), vm.uiState.value.overview!!.periodStart)

        // Stepping back enables next; stepping next clamps at current week.
        vm.selectPreviousPeriod()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canGoNext)
        assertEquals(LocalDate.of(2026, 12, 21), vm.uiState.value.overview!!.periodStart)

        vm.selectNextPeriod()
        vm.selectNextPeriod() // should clamp safely at current week
        advanceUntilIdle()
        assertFalse(vm.uiState.value.canGoNext)
        assertEquals(LocalDate.of(2026, 12, 28), vm.uiState.value.overview!!.periodStart)

        // Switch to Month view.
        vm.selectPeriodType(AnalyticsPeriodType.MONTH)
        advanceUntilIdle()
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.value.overview!!.periodStart)

        // Date rolls into January 2027 -> current period follows automatically.
        dateProvider.state.value = LocalDate.of(2027, 1, 2)
        advanceUntilIdle()
        assertEquals(LocalDate.of(2027, 1, 1), vm.uiState.value.overview!!.periodStart)
        assertEquals(YearMonth.of(2027, 1), vm.uiState.value.heatmapMonth)

        // Trend bar selection toggles on/off.
        vm.selectTrendBar(0)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.selectedTrendIndex)
        vm.selectTrendBar(0)
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.selectedTrendIndex)

        // Heatmap month navigation clamps at current month and selects dates cleanly.
        assertFalse(vm.uiState.value.canGoNextHeatmapMonth)
        vm.selectPreviousHeatmapMonth()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canGoNextHeatmapMonth)
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value.heatmapMonth)

        vm.selectCalendarDate(today)
        advanceUntilIdle()
        assertEquals(today, vm.uiState.value.selectedCalendarCell?.date)
        assertEquals(1, vm.uiState.value.selectedCalendarCell?.completedCount)

        vm.selectNextHeatmapMonth()
        vm.selectNextHeatmapMonth() // clamps safely
        advanceUntilIdle()
        assertFalse(vm.uiState.value.canGoNextHeatmapMonth)
        assertEquals(YearMonth.of(2027, 1), vm.uiState.value.heatmapMonth)

        job.cancel()
    }
}
