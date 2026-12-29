package com.habitvault.app.data.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.ReminderRescheduleReceiver
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.usecase.BuildWidgetSnapshotUseCase
import com.habitvault.app.presentation.widget.HabitVaultWidgetReceiver
import com.habitvault.app.presentation.widget.HabitWidgetMidnightReceiver
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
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
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

private class NoOpReminderScheduler : HabitReminderScheduler {
    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) = Unit
    override fun rescheduleAll(habits: List<Habit>) = Unit
    override fun canScheduleExactAlarms(): Boolean = true
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetCompletionAndRefreshTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var refreshCount: AtomicInteger

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_widget_${System.nanoTime()}.db")
        refreshCount = AtomicInteger(0)
        database = Room.databaseBuilder(context, HabitVaultDatabase::class.java, dbFile.absolutePath)
            .addMigrations(HabitVaultDatabase.MIGRATION_1_2, HabitVaultDatabase.MIGRATION_2_3)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(
            database = database,
            onDataChanged = { refreshCount.incrementAndGet() }
        )
    }

    @After
    fun tearDown() {
        database.close()
        dbFile.delete()
    }

    @Test
    fun widgetSetHabitCompletionSyncsWithRoomAndPreventsDuplicateRefresh() = runTest {
        val today = LocalDate.of(2026, 3, 10)
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Hydrate",
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.DROP,
                color = HabitColor.BLUE,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = null,
                startDate = today
            )
        )
        assertEquals(1, refreshCount.get())

        val snapshotUseCase = BuildWidgetSnapshotUseCase(repository)
        assertEquals(0, snapshotUseCase(today).completedCount)

        // Complete from widget path.
        val firstChange = repository.setHabitCompletion(habitId, today, completed = true)
        assertTrue(firstChange)
        assertEquals(2, refreshCount.get())
        assertTrue(repository.isHabitCompletedOnDate(habitId, today))
        assertEquals(100, snapshotUseCase(today).completionPercent)

        // Duplicate complete must be idempotent and not trigger redundant refresh.
        val duplicateChange = repository.setHabitCompletion(habitId, today, completed = true)
        assertFalse(duplicateChange)
        assertEquals(2, refreshCount.get())
        assertEquals(1, repository.observeAllCompletionLogs().first().size)

        // Uncomplete from widget path.
        val removed = repository.setHabitCompletion(habitId, today, completed = false)
        assertTrue(removed)
        assertEquals(3, refreshCount.get())
        assertFalse(repository.isHabitCompletedOnDate(habitId, today))
        assertEquals(0, snapshotUseCase(today).completionPercent)

        // Duplicate uncomplete is idempotent and does not trigger redundant refresh.
        val duplicateRemove = repository.setHabitCompletion(habitId, today, completed = false)
        assertFalse(duplicateRemove)
        assertEquals(3, refreshCount.get())
    }

    @Test
    fun editArchiveUnarchiveCategoryUpdateAndDeleteTriggerWidgetRefresh() = runTest {
        val today = LocalDate.of(2026, 3, 10)
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Read",
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.BOOK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = null,
                startDate = today
            )
        )
        assertEquals(1, refreshCount.get())

        // Edit habit
        repository.updateHabit(
            habitId,
            HabitDraft(
                name = "Read 20m",
                description = "Evening",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.BOOK,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = null,
                startDate = today
            )
        )
        assertEquals(2, refreshCount.get())

        // Archive and unarchive
        repository.setHabitArchived(habitId, archived = true)
        assertEquals(3, refreshCount.get())
        assertTrue(BuildWidgetSnapshotUseCase(repository)(today).habits.isEmpty())

        repository.setHabitArchived(habitId, archived = false)
        assertEquals(4, refreshCount.get())
        assertEquals(1, BuildWidgetSnapshotUseCase(repository)(today).habits.size)

        // Category rename updates widget subtitle
        val category = repository.observeCategories().first().first()
        repository.updateCategory(
            category.id,
            HabitCategoryDraft(name = "Wellness", icon = category.icon, color = HabitColor.fromKey(category.colorKey))
        )
        assertEquals(5, refreshCount.get())
        assertEquals("Wellness", BuildWidgetSnapshotUseCase(repository)(today).habits.single().categoryName)

        // Toggle completion
        val toggled = repository.toggleHabitCompletion(habitId, today)
        assertTrue(toggled)
        assertEquals(6, refreshCount.get())

        // Delete habit
        repository.deleteHabit(habitId)
        assertEquals(7, refreshCount.get())
        assertTrue(BuildWidgetSnapshotUseCase(repository)(today).habits.isEmpty())
    }

    @Test
    fun backupRestoreTriggersWidgetRefreshCallback() = runTest {
        val today = LocalDate.of(2026, 3, 10)
        val restoredCount = AtomicInteger(0)
        val dateProvider = AndroidCurrentDateProvider(
            context = null,
            nowProvider = { ZonedDateTime.of(2026, 3, 10, 12, 0, 0, 0, ZoneId.of("UTC")) }
        )
        val backupManager = LocalBackupManager(
            context = context,
            database = database,
            habitRepository = repository,
            reminderScheduler = NoOpReminderScheduler(),
            currentDateProvider = dateProvider,
            onDataRestored = { restoredCount.incrementAndGet() }
        )

        repository.createHabit(
            HabitDraft(
                name = "Meditate",
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.MOON,
                color = HabitColor.INDIGO,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = null,
                startDate = today
            )
        )
        val payload = backupManager.buildBackupPayload()
        assertEquals(0, restoredCount.get())

        backupManager.restoreBackup(payload)
        assertEquals(1, restoredCount.get())
    }

    @Test
    fun midnightRefreshAlarmSchedulesReplacesAndCancelsSafely() = runTest {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 3, 10, 22, 30, 0, 0, zone)
        val updater = GlanceHabitWidgetUpdater(
            context = context,
            nowProvider = { now }
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        updater.scheduleMidnightRefresh()
        val firstAlarm = shadowAlarmManager.scheduledAlarms.lastOrNull()
        assertNotNull(firstAlarm)
        assertTrue(firstAlarm!!.isAllowWhileIdle)
        val expectedTriggerMillis = ZonedDateTime.of(2026, 3, 11, 0, 0, 2, 0, zone)
            .toInstant().toEpochMilli()
        assertEquals(expectedTriggerMillis, firstAlarm.triggerAtTime)
        val delayMinutes = Duration.ofMillis(firstAlarm.triggerAtTime - now.toInstant().toEpochMilli()).toMinutes()
        assertEquals(90L, delayMinutes)

        // Calling again replaces rather than stacking alarms.
        updater.scheduleMidnightRefresh()
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        // Cancellation clears the scheduled alarm.
        updater.cancelMidnightRefresh()
        assertNull(shadowAlarmManager.nextScheduledAlarm)

        // Safe when no launcher/widget host is attached.
        updater.refreshAllNow()
    }

    @Test
    fun dateProviderNotifiesWidgetOnlyWhenDateActuallyChanges() {
        val zone = ZoneId.of("UTC")
        var currentTime = ZonedDateTime.of(2026, 3, 10, 23, 55, 0, 0, zone)
        val dateChangedCount = AtomicInteger(0)
        val provider = AndroidCurrentDateProvider(
            context = null,
            nowProvider = { currentTime },
            onDateChanged = { dateChangedCount.incrementAndGet() }
        )

        // Same day refresh -> no callback
        provider.refreshNow()
        assertEquals(0, dateChangedCount.get())

        // Cross midnight -> callback fires once
        currentTime = ZonedDateTime.of(2026, 3, 11, 0, 0, 5, 0, zone)
        provider.refreshNow()
        assertEquals(1, dateChangedCount.get())
        assertEquals(LocalDate.of(2026, 3, 11), provider.currentDate.value)

        // Subsequent same-day refresh -> no duplicate callback
        currentTime = ZonedDateTime.of(2026, 3, 11, 8, 0, 0, 0, zone)
        provider.refreshNow()
        assertEquals(1, dateChangedCount.get())
    }

    @Test
    fun rescheduleReceiverCoversBootUpdateTimeAndTimezoneForWidgets() {
        assertTrue(Intent.ACTION_BOOT_COMPLETED in ReminderRescheduleReceiver.WIDGET_REFRESH_ACTIONS)
        assertTrue(Intent.ACTION_MY_PACKAGE_REPLACED in ReminderRescheduleReceiver.WIDGET_REFRESH_ACTIONS)
        assertTrue(Intent.ACTION_TIMEZONE_CHANGED in ReminderRescheduleReceiver.WIDGET_REFRESH_ACTIONS)
        assertTrue(Intent.ACTION_TIME_CHANGED in ReminderRescheduleReceiver.WIDGET_REFRESH_ACTIONS)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun refreshRequestsCoalesceAndFlushDoesNotRunWhenIdle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val executions = AtomicInteger(0)
        val updater = GlanceHabitWidgetUpdater(
            context = context,
            scope = scope,
            refreshAction = {
                executions.incrementAndGet()
                delay(10)
            }
        )

        // Burst of 5 rapid refresh requests before the coroutine starts drains once.
        repeat(5) { updater.requestRefresh() }
        advanceUntilIdle()
        assertEquals(1, executions.get())

        // Flush when nothing is queued must be a no-op.
        updater.flushPendingRefresh()
        assertEquals(1, executions.get())

        // Queued request followed immediately by flush runs exactly once and awaits completion.
        updater.requestRefresh()
        val flushJob = launch { updater.flushPendingRefresh() }
        advanceUntilIdle()
        flushJob.join()
        assertEquals(2, executions.get())
    }

    @Test
    fun refreshDateSilentlyUpdatesDateWithoutTriggeringCallback() {
        val zone = ZoneId.of("UTC")
        var currentTime = ZonedDateTime.of(2026, 3, 10, 23, 59, 0, 0, zone)
        val callbackCount = AtomicInteger(0)
        val provider = AndroidCurrentDateProvider(
            context = null,
            nowProvider = { currentTime },
            onDateChanged = { callbackCount.incrementAndGet() }
        )

        currentTime = ZonedDateTime.of(2026, 3, 11, 0, 1, 0, 0, zone)
        val updatedDate = provider.refreshDateSilently()
        assertEquals(LocalDate.of(2026, 3, 11), updatedDate)
        assertEquals(LocalDate.of(2026, 3, 11), provider.currentDate.value)
        assertEquals(0, callbackCount.get())
    }

    @Test
    fun widgetReceiverOnUpdateRecoversAlarmAndOnDisabledCancelsIt() {
        val app = ApplicationProvider.getApplicationContext<HabitVaultApplication>()
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        val receiver = HabitVaultWidgetReceiver()

        // Ensure clean state first.
        app.container.widgetUpdater.cancelMidnightRefresh()
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Simulate empty widgetIds -> does not schedule an alarm.
        HabitVaultWidgetReceiver.ensureMidnightAlarmForUpdate(app, intArrayOf())
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Simulate onUpdate with an active widget ID -> alarm recovered.
        HabitVaultWidgetReceiver.ensureMidnightAlarmForUpdate(app, intArrayOf(42))
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        // Simulate removing last widget -> alarm cancelled.
        receiver.onDisabled(app)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun midnightReceiverCancelsAlarmWhenNoWidgetsArePinned() = runTest {
        val app = ApplicationProvider.getApplicationContext<HabitVaultApplication>()
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val existingIds = appWidgetManager.getAppWidgetIds(
            ComponentName(app, HabitVaultWidgetReceiver::class.java)
        )
        assertEquals(0, existingIds.size)

        // Arm an orphaned midnight alarm.
        app.container.widgetUpdater.scheduleMidnightRefresh()
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        HabitWidgetMidnightReceiver.handleMidnightRefresh(app)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }
}
