package com.habitvault.app.presentation

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.presentation.dashboard.DashboardViewModel
import com.habitvault.app.presentation.habits.HabitsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private class StaticDateProvider(initial: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class InAppCompletionNotificationCleanupTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.of(2026, 3, 10)
    private val zone = ZoneId.of("UTC")

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var notificationManager: NotificationManager
    private lateinit var cancelledIds: MutableList<Long>
    private lateinit var dateProvider: StaticDateProvider
    private lateinit var toggleUseCase: ToggleHabitCompletionUseCase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(database)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        cancelledIds = mutableListOf()
        dateProvider = StaticDateProvider(today)
        toggleUseCase = ToggleHabitCompletionUseCase(
            habitRepository = repository,
            currentDateProvider = dateProvider,
            onCompletedToday = { habitId ->
                cancelledIds.add(habitId)
                HabitNotificationHelper.cancelHabitNotification(context, habitId)
            }
        )
        HabitNotificationHelper.ensureChannel(context)
    }

    @After
    fun tearDown() {
        notificationManager.cancelAll()
        database.close()
        Dispatchers.resetMain()
    }

    private suspend fun createHabit(name: String): Habit {
        val id = repository.createHabit(
            HabitDraft(
                name = name,
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.CHECK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = LocalTime.of(8, 0),
                startDate = today.minusDays(5)
            )
        )
        return repository.getHabitById(id)!!
    }

    private fun postNotification(habit: Habit) {
        val notification = HabitNotificationHelper.buildReminderNotification(context, habit, today)
        notificationManager.notify(HabitNotificationHelper.notificationIdFor(habit.id), notification)
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(15L)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    @Test
    fun dashboardCompletionCancelsOnlyTargetNotificationAndPreservesAlarms() = runBlocking {
        val habitA = createHabit("Drink water")
        val habitB = createHabit("Read book")
        postNotification(habitA)
        postNotification(habitB)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        val now = ZonedDateTime.of(2026, 3, 10, 8, 5, 0, 0, zone)
        val scheduler = AndroidHabitReminderScheduler(context, nowProvider = { now })
        scheduler.scheduleReminder(habitA)
        scheduler.scheduleSnooze(habitA, delayMinutes = 10L, reminderDate = today)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        val viewModel = DashboardViewModel(
            observeDashboardSummaryUseCase = ObserveDashboardSummaryUseCase(repository),
            toggleHabitCompletionUseCase = toggleUseCase,
            currentDateProvider = dateProvider
        )
        try {
            viewModel.toggleHabitCompletion(habitA.id)
            val shadowNotifications = shadowOf(notificationManager)
            awaitUntil {
                repository.isHabitCompletedOnDate(habitA.id, today) &&
                    cancelledIds.contains(habitA.id) &&
                    shadowNotifications.getNotification(HabitNotificationHelper.notificationIdFor(habitA.id)) == null
            }

            assertEquals(listOf(habitA.id), cancelledIds)

            // Target notification is gone; unrelated habit notification remains visible.
            assertNull(shadowNotifications.getNotification(HabitNotificationHelper.notificationIdFor(habitA.id)))
            assertNotNull(shadowNotifications.getNotification(HabitNotificationHelper.notificationIdFor(habitB.id)))

            // Normal recurring reminder and snooze alarm scheduling are preserved.
            assertEquals(2, shadowAlarmManager.scheduledAlarms.size)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun habitsScreenCompletionCancelsTodayNotificationButPastDateDoesNot() = runBlocking {
        val habit = createHabit("Meditate")
        postNotification(habit)

        val viewModel = HabitsViewModel(
            observeHabitsWithProgressUseCase = ObserveHabitsWithProgressUseCase(repository),
            toggleHabitCompletionUseCase = toggleUseCase,
            deleteHabitUseCase = DeleteHabitUseCase(repository),
            currentDateProvider = dateProvider,
            habitRepository = repository,
            setHabitArchivedUseCase = SetHabitArchivedUseCase(repository)
        )
        try {
            // Check off yesterday -> must NOT cancel today's reminder notification.
            viewModel.selectDate(today.minusDays(1))
            viewModel.toggleHabitCompletion(habit.id)
            awaitUntil { repository.isHabitCompletedOnDate(habit.id, today.minusDays(1)) }
            assertTrue(cancelledIds.isEmpty())
            assertNotNull(shadowOf(notificationManager).getNotification(HabitNotificationHelper.notificationIdFor(habit.id)))

            // Switch back to today and complete -> cancels today's notification.
            viewModel.jumpToToday()
            viewModel.toggleHabitCompletion(habit.id)
            awaitUntil { repository.isHabitCompletedOnDate(habit.id, today) && cancelledIds.contains(habit.id) }
            assertEquals(listOf(habit.id), cancelledIds)
            assertNull(shadowOf(notificationManager).getNotification(HabitNotificationHelper.notificationIdFor(habit.id)))

            // Uncompleting today does NOT trigger another notification cancel.
            viewModel.toggleHabitCompletion(habit.id)
            awaitUntil { !repository.isHabitCompletedOnDate(habit.id, today) }
            assertEquals(listOf(habit.id), cancelledIds)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun archivedAndDeletedHabitsAreSafelyRejectedWithoutDbWritesOrNotificationCancels() = runTest {
        val archivedHabit = createHabit("Old stretch")
        repository.setHabitArchived(archivedHabit.id, archived = true)
        postNotification(archivedHabit)

        val archivedResult = toggleUseCase(archivedHabit.id, today)
        assertFalse(archivedResult)
        assertFalse(repository.isHabitCompletedOnDate(archivedHabit.id, today))
        assertTrue(cancelledIds.isEmpty())

        val deletedResult = toggleUseCase(999L, today)
        assertFalse(deletedResult)
        assertTrue(cancelledIds.isEmpty())
        assertEquals(0, repository.observeAllCompletionLogs().first().size)
    }

    @Test
    fun duplicateSetHabitCompletionRemainsIdempotent() = runTest {
        val habit = createHabit("Journal")
        assertTrue(repository.setHabitCompletion(habit.id, today, completed = true))
        assertFalse(repository.setHabitCompletion(habit.id, today, completed = true))
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
    }
}
