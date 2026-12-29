package com.habitvault.app.data.reminder

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.widget.HabitWidgetUpdater
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.runTest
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
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

private class FixedDateProvider(initial: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(initial)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

private class TrackingWidgetUpdater : HabitWidgetUpdater {
    val requestCount = AtomicInteger(0)
    val refreshNowCount = AtomicInteger(0)
    val flushCount = AtomicInteger(0)

    override fun requestRefresh() {
        requestCount.incrementAndGet()
    }

    override suspend fun refreshAllNow() {
        refreshNowCount.incrementAndGet()
    }

    override suspend fun flushPendingRefresh() {
        flushCount.incrementAndGet()
    }

    override fun scheduleMidnightRefresh() = Unit
    override fun cancelMidnightRefresh() = Unit
}

private class TrackingReminderScheduler : HabitReminderScheduler {
    val scheduledSnoozes = mutableListOf<Triple<Long, Long, LocalDate?>>()
    val cancelledReminders = mutableListOf<Long>()
    val cancelledSnoozes = mutableListOf<Long>()

    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) {
        cancelledReminders.add(habitId)
    }

    override fun rescheduleAll(habits: List<Habit>) = Unit

    override fun scheduleSnooze(habit: Habit, delayMinutes: Long, reminderDate: LocalDate?) {
        scheduledSnoozes.add(Triple(habit.id, delayMinutes, reminderDate))
    }

    override fun cancelSnooze(habitId: Long) {
        cancelledSnoozes.add(habitId)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ActionableReminderTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var widgetUpdater: TrackingWidgetUpdater
    private lateinit var scheduler: TrackingReminderScheduler
    private lateinit var cancelledNotifications: MutableList<Long>

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 3, 10)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_actionable_reminder_${System.nanoTime()}.db")
        widgetUpdater = TrackingWidgetUpdater()
        scheduler = TrackingReminderScheduler()
        cancelledNotifications = mutableListOf()
        database = Room.databaseBuilder(context, HabitVaultDatabase::class.java, dbFile.absolutePath)
            .addMigrations(HabitVaultDatabase.MIGRATION_1_2, HabitVaultDatabase.MIGRATION_2_3)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(
            database = database,
            onDataChanged = { widgetUpdater.requestRefresh() }
        )
        ReminderSnoozeStore(context).clearAll()
    }

    @After
    fun tearDown() {
        ReminderSnoozeStore(context).clearAll()
        database.close()
        dbFile.delete()
    }

    private suspend fun createActiveHabit(
        name: String = "Morning walk",
        reminderTime: LocalTime? = LocalTime.of(8, 0)
    ): Habit {
        val id = repository.createHabit(
            HabitDraft(
                name = name,
                description = "Walk 20 min",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.CHECK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = reminderTime,
                startDate = today
            )
        )
        // Reset counter after fixture creation.
        widgetUpdater.requestCount.set(0)
        return repository.getHabitById(id)!!
    }

    @Test
    fun notificationIncludesMarkCompleteAndSnoozeActionsAndDisjointRequestCodes() {
        val habit = Habit(
            id = 42L,
            name = "Meditate",
            description = "10 minutes",
            isArchived = false,
            createdAtEpochMillis = 0L,
            categoryId = 1L,
            categoryName = "Mindfulness",
            icon = HabitIcon.MOON,
            color = HabitColor.TEAL,
            frequency = HabitFrequency(),
            reminderTime = LocalTime.of(8, 0),
            startDate = today
        )

        val notification = HabitNotificationHelper.buildReminderNotification(context, habit, today)
        assertNotNull(notification.actions)
        assertEquals(2, notification.actions.size)
        assertEquals("Mark complete", notification.actions[0].title.toString())
        assertEquals("Snooze 10m", notification.actions[1].title.toString())
        assertNotNull(notification.actions[0].actionIntent)
        assertNotNull(notification.actions[1].actionIntent)

        val codes = setOf(
            HabitNotificationHelper.notificationIdFor(habit.id),
            AndroidHabitReminderScheduler.requestCodeFor(habit.id),
            AndroidHabitReminderScheduler.snoozeRequestCodeFor(habit.id),
            HabitNotificationHelper.markCompleteRequestCodeFor(habit.id),
            HabitNotificationHelper.snoozeActionRequestCodeFor(habit.id)
        )
        assertEquals(5, codes.size)

        val receiverInfo = context.packageManager.getReceiverInfo(
            ComponentName(context, HabitReminderActionReceiver::class.java),
            PackageManager.GET_META_DATA
        )
        assertFalse(receiverInfo.exported)
    }

    @Test
    fun markCompletePersistsToRoomRefreshesWidgetsAndCancelsSnoozeAndNotification() = runTest {
        val habit = createActiveHabit()
        val outcome = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
            habitId = habit.id,
            reminderEpochDay = today.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )

        assertEquals(ReminderActionOutcome.Completed(changed = true), outcome)
        assertTrue(repository.isHabitCompletedOnDate(habit.id, today))
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
        assertEquals(1, widgetUpdater.requestCount.get())
        assertEquals(1, widgetUpdater.flushCount.get())
        assertEquals(0, widgetUpdater.refreshNowCount.get())
        assertEquals(listOf(habit.id), scheduler.cancelledSnoozes)
        assertEquals(listOf(habit.id), cancelledNotifications)
    }

    @Test
    fun duplicateMarkCompleteDoesNotCreateDuplicateLogsOrExtraRefresh() = runTest {
        val habit = createActiveHabit()
        val first = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
            habitId = habit.id,
            reminderEpochDay = today.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )
        val second = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
            habitId = habit.id,
            reminderEpochDay = today.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )

        assertEquals(ReminderActionOutcome.Completed(changed = true), first)
        assertEquals(ReminderActionOutcome.Completed(changed = false), second)
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
        assertEquals(1, widgetUpdater.requestCount.get())
        assertEquals(1, widgetUpdater.flushCount.get())
        assertEquals(1, widgetUpdater.refreshNowCount.get())
        assertEquals(2, cancelledNotifications.size)
    }

    @Test
    fun archivedAndDeletedHabitsRejectActionsAndCleanUpState() = runTest {
        val archivedHabit = createActiveHabit(name = "Old habit")
        repository.setHabitArchived(archivedHabit.id, archived = true)
        widgetUpdater.requestCount.set(0)

        val archivedOutcome = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
            habitId = archivedHabit.id,
            reminderEpochDay = today.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )
        assertEquals(ReminderActionOutcome.RejectedArchived, archivedOutcome)
        assertFalse(repository.isHabitCompletedOnDate(archivedHabit.id, today))
        assertTrue(archivedHabit.id in scheduler.cancelledReminders)
        assertTrue(archivedHabit.id in cancelledNotifications)

        val deletedOutcome = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_SNOOZE_10M,
            habitId = 999L,
            reminderEpochDay = today.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )
        assertEquals(ReminderActionOutcome.RejectedDeleted, deletedOutcome)
        assertTrue(999L in scheduler.cancelledReminders)
        assertTrue(999L in cancelledNotifications)
    }

    @Test
    fun staleDateActionIsRejectedWithoutPersistingCompletionOrSnooze() = runTest {
        val habit = createActiveHabit()
        val yesterday = today.minusDays(1)

        val outcome = executeReminderAction(
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
            habitId = habit.id,
            reminderEpochDay = yesterday.toEpochDay(),
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = FixedDateProvider(today),
            widgetUpdater = widgetUpdater,
            cancelNotification = { cancelledNotifications.add(it) }
        )

        assertEquals(ReminderActionOutcome.RejectedStaleDate, outcome)
        assertFalse(repository.isHabitCompletedOnDate(habit.id, yesterday))
        assertFalse(repository.isHabitCompletedOnDate(habit.id, today))
        assertEquals(listOf(habit.id), scheduler.cancelledSnoozes)
        assertEquals(listOf(habit.id), cancelledNotifications)
        assertTrue(scheduler.scheduledSnoozes.isEmpty())
    }

    @Test
    fun concurrentMarkCompleteAndSnoozeAreSerializedSafely() = runTest {
        val habit = createActiveHabit()
        val sharedMutex = Mutex()
        val dateProvider = FixedDateProvider(today)

        val completeDeferred = async {
            executeReminderAction(
                action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE,
                habitId = habit.id,
                reminderEpochDay = today.toEpochDay(),
                habitRepository = repository,
                reminderScheduler = scheduler,
                currentDateProvider = dateProvider,
                widgetUpdater = widgetUpdater,
                cancelNotification = { cancelledNotifications.add(it) },
                mutex = sharedMutex
            )
        }
        delay(1L)
        val snoozeDeferred = async {
            executeReminderAction(
                action = HabitReminderActionReceiver.ACTION_SNOOZE_10M,
                habitId = habit.id,
                reminderEpochDay = today.toEpochDay(),
                habitRepository = repository,
                reminderScheduler = scheduler,
                currentDateProvider = dateProvider,
                widgetUpdater = widgetUpdater,
                cancelNotification = { cancelledNotifications.add(it) },
                mutex = sharedMutex
            )
        }

        val outcomes = awaitAll(completeDeferred, snoozeDeferred)
        assertTrue(repository.isHabitCompletedOnDate(habit.id, today))
        // Either complete won first (snooze rejected as already completed) or snooze won first and complete cancelled it.
        assertTrue(ReminderActionOutcome.Completed(changed = true) in outcomes)
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
    }

    @Test
    fun snoozeSchedulesOneTimeAlarmPreventsDuplicatesAndPreservesNormalReminder() = runTest {
        val habit = createActiveHabit(reminderTime = LocalTime.of(8, 0))
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        var now = ZonedDateTime.of(2026, 3, 10, 8, 1, 0, 0, zone)
        val realScheduler = AndroidHabitReminderScheduler(context, nowProvider = { now })

        // Schedule normal recurring reminder (tomorrow at 08:00).
        realScheduler.scheduleReminder(habit)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val normalTrigger = shadowAlarmManager.scheduledAlarms.first().triggerAtTime

        // Schedule snooze (+10 min -> 08:11). Normal reminder MUST remain scheduled alongside it.
        realScheduler.scheduleSnooze(habit, delayMinutes = 10L, reminderDate = today)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        val expectedFirstSnooze = now.toInstant().toEpochMilli() + 10 * 60_000L
        val snoozeStore = ReminderSnoozeStore(context)
        assertEquals(expectedFirstSnooze, snoozeStore.getSnooze(habit.id)?.triggerAtEpochMillis)

        // Schedule snooze again 2 min later -> replaces previous snooze (no duplicate snooze alarm).
        now = now.plusMinutes(2)
        realScheduler.scheduleSnooze(habit, delayMinutes = 10L, reminderDate = today)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)
        val expectedSecondSnooze = now.toInstant().toEpochMilli() + 10 * 60_000L
        assertEquals(expectedSecondSnooze, snoozeStore.getSnooze(habit.id)?.triggerAtEpochMillis)
        assertTrue(shadowAlarmManager.scheduledAlarms.any { it.triggerAtTime == normalTrigger })
        assertTrue(shadowAlarmManager.scheduledAlarms.any { it.triggerAtTime == expectedSecondSnooze })

        // Cancel reminder cleans up BOTH regular and snooze alarms.
        realScheduler.cancelReminder(habit.id)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
        assertNull(snoozeStore.getSnooze(habit.id))
    }

    @Test
    fun restoreSnoozeAfterRebootReArmsActiveAndClearsExpiredOrCompleted() = runTest {
        val habit = createActiveHabit(reminderTime = LocalTime.of(8, 0))
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        val snoozeStore = ReminderSnoozeStore(context)

        val beforeReboot = ZonedDateTime.of(2026, 3, 10, 8, 1, 0, 0, zone)
        val targetSnoozeMillis = beforeReboot.toInstant().toEpochMilli() + 10 * 60_000L
        snoozeStore.saveSnooze(habit.id, targetSnoozeMillis, today)

        // Reboot at 08:05 -> snooze still in future, uncompleted -> restored.
        val afterRebootActive = ZonedDateTime.of(2026, 3, 10, 8, 5, 0, 0, zone)
        val activeScheduler = AndroidHabitReminderScheduler(context, nowProvider = { afterRebootActive })
        activeScheduler.restoreSnoozeIfActive(habit, isCompletedToday = false)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        assertEquals(targetSnoozeMillis, shadowAlarmManager.scheduledAlarms.first().triggerAtTime)

        // If habit was completed -> cleared and cancelled.
        activeScheduler.restoreSnoozeIfActive(habit, isCompletedToday = true)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
        assertNull(snoozeStore.getSnooze(habit.id))

        // If snooze expired before reboot (08:20) -> cleared without scheduling.
        snoozeStore.saveSnooze(habit.id, targetSnoozeMillis, today)
        val afterExpiry = ZonedDateTime.of(2026, 3, 10, 8, 20, 0, 0, zone)
        val expiryScheduler = AndroidHabitReminderScheduler(context, nowProvider = { afterExpiry })
        expiryScheduler.restoreSnoozeIfActive(habit, isCompletedToday = false)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
        assertNull(snoozeStore.getSnooze(habit.id))
    }
}
