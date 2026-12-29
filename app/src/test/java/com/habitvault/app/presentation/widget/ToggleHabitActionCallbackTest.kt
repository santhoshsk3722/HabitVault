package com.habitvault.app.presentation.widget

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
import com.habitvault.app.domain.widget.HabitWidgetUpdater
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

private class RecordingWidgetUpdater : HabitWidgetUpdater {
    val requestCount = AtomicInteger(0)
    val refreshNowCount = AtomicInteger(0)
    val flushCount = AtomicInteger(0)
    val scheduleCount = AtomicInteger(0)
    val cancelCount = AtomicInteger(0)

    override fun requestRefresh() {
        requestCount.incrementAndGet()
    }

    override suspend fun refreshAllNow() {
        refreshNowCount.incrementAndGet()
    }

    override suspend fun flushPendingRefresh() {
        flushCount.incrementAndGet()
    }

    override fun scheduleMidnightRefresh() {
        scheduleCount.incrementAndGet()
    }

    override fun cancelMidnightRefresh() {
        cancelCount.incrementAndGet()
    }
}

private class TestDateProvider(initial: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

private class FakeToggleHabitRepository(
    initialHabits: List<Habit>,
    private val updater: RecordingWidgetUpdater,
    private val throwOnWrite: Throwable? = null,
    private val writeDelayMs: Long = 0L
) : HabitRepository {
    private val habits = initialHabits.associateBy { it.id }.toMutableMap()
    private val completions = mutableSetOf<Pair<Long, LocalDate>>()
    val setCompletionCalls = AtomicInteger(0)

    override fun observeActiveHabits(): Flow<List<Habit>> = flowOf(habits.values.filter { !it.isArchived })
    override fun observeAllHabits(): Flow<List<Habit>> = flowOf(habits.values.toList())
    override fun observeHabitById(habitId: Long): Flow<Habit?> = flowOf(habits[habitId])
    override fun observeCategories(): Flow<List<HabitCategory>> = flowOf(emptyList())
    override fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>> = flowOf(emptyList())
    override suspend fun getActiveHabitsSnapshot(): List<Habit> = habits.values.filter { !it.isArchived }
    override suspend fun getHabitById(habitId: Long): Habit? = habits[habitId]
    override suspend fun isHabitCompletedOnDate(habitId: Long, date: LocalDate): Boolean =
        (habitId to date) in completions

    override suspend fun createHabit(draft: HabitDraft): Long = 0L
    override suspend fun updateHabit(habitId: Long, draft: HabitDraft) = Unit
    override suspend fun setHabitArchived(habitId: Long, archived: Boolean) = Unit
    override suspend fun deleteHabit(habitId: Long) {
        habits.remove(habitId)
    }

    override suspend fun createCategory(draft: HabitCategoryDraft): Long = 0L
    override suspend fun updateCategory(categoryId: Long, draft: HabitCategoryDraft) = Unit
    override suspend fun reorderCategories(orderedCategoryIds: List<Long>) = Unit
    override suspend fun deleteCategoryIfUnused(categoryId: Long): CategoryDeleteOutcome =
        CategoryDeleteOutcome.Deleted

    override suspend fun findCategoryByNameIgnoringCase(name: String): HabitCategory? = null

    override suspend fun setHabitCompletion(habitId: Long, date: LocalDate, completed: Boolean): Boolean {
        setCompletionCalls.incrementAndGet()
        if (writeDelayMs > 0L) delay(writeDelayMs)
        if (throwOnWrite != null) throw throwOnWrite
        val changed = if (completed) {
            completions.add(habitId to date)
        } else {
            completions.remove(habitId to date)
        }
        if (changed) {
            updater.requestRefresh()
        }
        return changed
    }

    override suspend fun toggleHabitCompletion(habitId: Long, date: LocalDate): Boolean = false
}

class ToggleHabitActionCallbackTest {

    private val today = LocalDate.of(2026, 3, 10)

    private fun habit(id: Long, archived: Boolean = false) = Habit(
        id = id,
        name = "Habit $id",
        description = "",
        isArchived = archived,
        createdAtEpochMillis = 1_000L,
        categoryId = 1L,
        categoryName = "Health",
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = HabitFrequency(),
        reminderTime = null,
        startDate = today
    )

    @Test
    fun archivedHabitCompletionIsRejectedAndRefreshesWidget() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(listOf(habit(1L, archived = true)), updater)
        val outcome = executeWidgetToggle(
            habitRepository = repo,
            currentDateProvider = TestDateProvider(today),
            widgetUpdater = updater,
            habitId = 1L,
            targetCompleted = true,
            dateEpochDay = today.toEpochDay()
        )

        assertEquals(WidgetToggleOutcome.RejectedArchived, outcome)
        assertEquals(0, repo.setCompletionCalls.get())
        assertFalse(repo.isHabitCompletedOnDate(1L, today))
        assertEquals(1, updater.refreshNowCount.get())
    }

    @Test
    fun deletedHabitCompletionIsRejectedAndRefreshesWidget() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(emptyList(), updater)
        val outcome = executeWidgetToggle(
            habitRepository = repo,
            currentDateProvider = TestDateProvider(today),
            widgetUpdater = updater,
            habitId = 99L,
            targetCompleted = true,
            dateEpochDay = today.toEpochDay()
        )

        assertEquals(WidgetToggleOutcome.RejectedDeleted, outcome)
        assertEquals(0, repo.setCompletionCalls.get())
        assertEquals(1, updater.refreshNowCount.get())
    }

    @Test
    fun staleDateTapIsRejectedWithoutWritingAndRefreshesWidget() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(listOf(habit(1L)), updater)
        val yesterday = today.minusDays(1)
        val outcome = executeWidgetToggle(
            habitRepository = repo,
            currentDateProvider = TestDateProvider(today),
            widgetUpdater = updater,
            habitId = 1L,
            targetCompleted = true,
            dateEpochDay = yesterday.toEpochDay()
        )

        assertEquals(WidgetToggleOutcome.RejectedStaleDate, outcome)
        assertEquals(0, repo.setCompletionCalls.get())
        assertFalse(repo.isHabitCompletedOnDate(1L, yesterday))
        assertFalse(repo.isHabitCompletedOnDate(1L, today))
        assertEquals(1, updater.refreshNowCount.get())
    }

    @Test
    fun appliedToggleFlushesPendingRefreshWithoutDoubleRefreshing() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(listOf(habit(1L)), updater)

        val outcome = executeWidgetToggle(
            habitRepository = repo,
            currentDateProvider = TestDateProvider(today),
            widgetUpdater = updater,
            habitId = 1L,
            targetCompleted = true,
            dateEpochDay = today.toEpochDay()
        )

        assertEquals(WidgetToggleOutcome.Applied(changed = true), outcome)
        assertTrue(repo.isHabitCompletedOnDate(1L, today))
        assertEquals(1, updater.requestCount.get())
        assertEquals(1, updater.flushCount.get())
        assertEquals(0, updater.refreshNowCount.get())
    }

    @Test
    fun concurrentDuplicateTogglesAreSerializedAndOnlyChangeStateOnce() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(listOf(habit(1L)), updater, writeDelayMs = 20L)
        val sharedMutex = Mutex()
        val dateProvider = TestDateProvider(today)

        val results = listOf(
            async {
                executeWidgetToggle(repo, dateProvider, updater, 1L, true, today.toEpochDay(), sharedMutex)
            },
            async {
                executeWidgetToggle(repo, dateProvider, updater, 1L, true, today.toEpochDay(), sharedMutex)
            }
        ).awaitAll()

        assertEquals(1, results.count { it == WidgetToggleOutcome.Applied(changed = true) })
        assertEquals(1, results.count { it == WidgetToggleOutcome.Applied(changed = false) })
        assertEquals(1, updater.requestCount.get())
        assertEquals(1, updater.flushCount.get())
        assertEquals(1, updater.refreshNowCount.get())
    }

    @Test
    fun writeExceptionIsCaughtAndTriggersWidgetRefresh() = runTest {
        val updater = RecordingWidgetUpdater()
        val repo = FakeToggleHabitRepository(
            initialHabits = listOf(habit(1L)),
            updater = updater,
            throwOnWrite = IllegalStateException("FOREIGN KEY constraint failed")
        )

        val outcome = executeWidgetToggle(
            habitRepository = repo,
            currentDateProvider = TestDateProvider(today),
            widgetUpdater = updater,
            habitId = 1L,
            targetCompleted = true,
            dateEpochDay = today.toEpochDay()
        )

        assertTrue(outcome is WidgetToggleOutcome.Failed)
        assertEquals(1, updater.refreshNowCount.get())
    }
}
