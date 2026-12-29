package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.data.timer.HabitTimerStore
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.HabitProgressCalculator
import com.habitvault.app.domain.logic.RoutinePlannerCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.AddProgressEntryUseCase
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger

private class NoOpReminderScheduler : HabitReminderScheduler {
    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) = Unit
    override fun rescheduleAll(habits: List<Habit>) = Unit
}

private class FixedDateProvider(date: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(date)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AdvancedHabitTrackingTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var widgetRefreshes: AtomicInteger
    private val today = LocalDate.of(2026, 3, 10) // Tuesday

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        HabitTimerStore(context).clear()
        widgetRefreshes = AtomicInteger(0)
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(
            database = database,
            onDataChanged = { widgetRefreshes.incrementAndGet() }
        )
    }

    @After
    fun tearDown() {
        HabitTimerStore(context).clear()
        database.close()
    }

    @Test
    fun progressFormatHandlesDecimalPrecisionAndRejectsInvalidInputs() {
        // Exact scaled milli-units (zero floating-point drift).
        assertEquals(500_500L, HabitProgressFormat.parseNumericToScaled("500.50"))
        assertEquals(2_500L, HabitProgressFormat.parseNumericToScaled("2.5"))
        assertEquals(2_000_000L, HabitProgressFormat.parseNumericToScaled("2,000"))
        assertEquals("₹500.5", HabitProgressFormat.formatScaledValue(HabitTrackingType.NUMERIC, 500_500L, "₹"))
        assertEquals("2.5 L", HabitProgressFormat.formatScaledValue(HabitTrackingType.NUMERIC, 2_500L, "L"))
        assertEquals("500.5", HabitProgressFormat.formatScaledInput(HabitTrackingType.NUMERIC, 500_500L))

        // Duration minutes -> exact seconds.
        assertEquals(90L, HabitProgressFormat.parseDurationMinutesToSeconds("1.5"))
        assertEquals(3_600L, HabitProgressFormat.parseDurationMinutesToSeconds("60"))
        assertEquals("1m 30s", HabitProgressFormat.formatSecondsHuman(90L))
        assertEquals("1h", HabitProgressFormat.formatSecondsHuman(3_600L))
        assertEquals("01:30", HabitProgressFormat.formatTimerClock(90L))
        assertEquals("1:00:05", HabitProgressFormat.formatTimerClock(3_605L))

        // Invalid numeric & duration inputs rejected.
        assertNull(HabitProgressFormat.parseNumericToScaled(""))
        assertNull(HabitProgressFormat.parseNumericToScaled("0"))
        assertNull(HabitProgressFormat.parseNumericToScaled("-10"))
        assertNull(HabitProgressFormat.parseNumericToScaled("abc"))
        assertNull(HabitProgressFormat.parseDurationMinutesToSeconds("0"))
        assertNull(HabitProgressFormat.parseDurationMinutesToSeconds("-5"))
    }

    private fun habitDraft(
        name: String,
        trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
        targetValueScaled: Long? = null,
        targetUnit: String = "",
        targetDescription: String = "",
        startDate: LocalDate = today,
        frequency: HabitFrequency = HabitFrequency(type = HabitFrequencyType.DAILY),
        icon: HabitIcon = HabitIcon.CHECK,
        color: HabitColor = HabitColor.TEAL
    ): HabitDraft = HabitDraft(
        name = name,
        description = "",
        categoryId = 1L,
        icon = icon,
        color = color,
        frequency = frequency,
        reminderTime = null,
        startDate = startDate,
        trackingType = trackingType,
        targetValueScaled = targetValueScaled,
        targetUnit = targetUnit,
        targetDescription = targetDescription
    )

    @Test
    fun saveHabitUseCaseValidatesTrackingTargetsAndUnits() = runTest {
        val useCase = SaveHabitUseCase(repository, NoOpReminderScheduler())

        val missingNumericTarget = useCase(
            habitDraft(
                name = "Save Money",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = null,
                targetUnit = "₹"
            )
        )
        assertTrue(missingNumericTarget is SaveHabitResult.ValidationError)
        assertNotNull((missingNumericTarget as SaveHabitResult.ValidationError).targetError)

        val missingUnit = useCase(
            habitDraft(
                name = "Read Pages",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = 30_000L,
                targetUnit = "   "
            )
        )
        assertTrue(missingUnit is SaveHabitResult.ValidationError)
        assertNotNull((missingUnit as SaveHabitResult.ValidationError).targetError)

        val zeroDuration = useCase(
            habitDraft(
                name = "Deep Work",
                trackingType = HabitTrackingType.DURATION,
                targetValueScaled = 0L
            )
        )
        assertTrue(zeroDuration is SaveHabitResult.ValidationError)
        assertNotNull((zeroDuration as SaveHabitResult.ValidationError).targetError)

        val validDuration = useCase(
            habitDraft(
                name = "Deep Work",
                trackingType = HabitTrackingType.DURATION,
                targetValueScaled = 3_600L
            )
        )
        assertTrue(validDuration is SaveHabitResult.Success)
    }

    @Test
    fun multipleEntriesSyncCompletionEditDeleteAndHandleOverachievement() = runTest {
        val habitId = repository.createHabit(
            habitDraft(
                name = "Drink Water",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = 2_000_000L, // 2,000 ml
                targetUnit = "ml"
            )
        )
        val notified = mutableListOf<Long>()
        val addUseCase = AddProgressEntryUseCase(
            habitRepository = repository,
            currentDateProvider = FixedDateProvider(today),
            onTargetCompletedToday = { notified.add(it) }
        )

        // Entry 1: 750 ml (not yet complete)
        val (entry1, done1) = addUseCase(habitId, today, 750_000L, "Morning")
        assertTrue(entry1 > 0L)
        assertFalse(done1)
        assertTrue(notified.isEmpty())
        assertTrue(repository.observeAllCompletionLogs().first().isEmpty())

        // Entry 2: 1,250 ml -> reaches 2,000 ml exact -> auto-completes + cleans notification
        val (entry2, done2) = addUseCase(habitId, today, 1_250_000L, "Afternoon")
        assertTrue(done2)
        assertEquals(listOf(habitId), notified)
        assertEquals(1, repository.observeAllCompletionLogs().first().size)

        // Entry 3: +500 ml -> 2,500 ml (125% overachievement, clamped 100%, no duplicate completion log)
        val (entry3, done3) = addUseCase(habitId, today, 500_000L, "Evening")
        assertFalse(done3)
        assertEquals(1, repository.observeAllCompletionLogs().first().size)
        val habit = repository.getHabitById(habitId)!!
        val entriesOver = repository.observeProgressEntriesForHabitOnDate(habitId, today).first()
        val overSummary = HabitProgressCalculator.calculateDailySummary(habit, entriesOver, today)!!
        assertEquals(2_500_000L, overSummary.currentTotalScaled)
        assertEquals(125, overSummary.rawPercent)
        assertEquals(100, overSummary.clampedPercent)
        assertTrue(overSummary.isTargetReached)
        assertTrue(overSummary.isOverachieved)
        assertEquals(3, overSummary.entryCount)

        // Delete entry3 (still at 2,000 ml -> stays complete)
        assertTrue(repository.deleteProgressEntry(entry3))
        assertEquals(1, repository.observeAllCompletionLogs().first().size)

        // Edit entry2 down to 500 ml (total 1,250 ml -> auto-uncompletes)
        assertTrue(repository.updateProgressEntry(entry2, 500_000L, "Smaller bottle"))
        assertTrue(repository.observeAllCompletionLogs().first().isEmpty())

        // Verify analytics & routine planner reflect exact binary sync + measurable summary.
        val allLogs = repository.observeAllCompletionLogs().first()
        val completedDatesByHabit = allLogs.groupBy { it.habitId }.mapValues { (_, logs) ->
            logs.map { it.date }.toSet()
        }
        val analytics = HabitAnalyticsCalculator.calculateOverview(
            habits = listOf(habit),
            completedDatesByHabit = completedDatesByHabit,
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = today,
            today = today
        )
        assertEquals(0, analytics.totalPeriodCompletions)

        val entriesAfterEdit = repository.observeProgressEntriesForHabitOnDate(habitId, today).first()
        val planner = RoutinePlannerCalculator.calculateDailyPlanner(
            date = today,
            nowTime = LocalTime.of(15, 0),
            routines = emptyList(),
            habits = listOf(habit),
            completedDatesByHabit = completedDatesByHabit,
            entriesOnDateByHabit = mapOf(habitId to entriesAfterEdit)
        )
        val plannerItem = planner.unassignedGroup!!.habits.single()
        assertEquals(1_250_000L, plannerItem.measurableProgress?.currentTotalScaled)
        assertEquals(63, plannerItem.measurableProgress?.rawPercent)
    }

    @Test
    fun rejectsEntriesForInvalidValuesNonexistentArchivedAndFutureStartHabits() = runTest {
        val futureHabitId = repository.createHabit(
            habitDraft(
                name = "Future Habit",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = 10_000L,
                targetUnit = "pages",
                startDate = today.plusDays(3)
            )
        )
        val archivedHabitId = repository.createHabit(
            habitDraft(
                name = "Archived Habit",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = 10_000L,
                targetUnit = "pages"
            )
        )
        repository.setHabitArchived(archivedHabitId, true)

        assertEquals(-1L to false, repository.addProgressEntry(999_999L, today, 5_000L))
        assertEquals(-1L to false, repository.addProgressEntry(archivedHabitId, today, 5_000L))
        assertEquals(-1L to false, repository.addProgressEntry(futureHabitId, today, 0L))
        assertEquals(-1L to false, repository.addProgressEntry(futureHabitId, today, -5_000L))

        val futureHabit = repository.getHabitById(futureHabitId)!!
        val futureSummary = HabitProgressCalculator.calculateDailySummary(
            habit = futureHabit,
            entries = emptyList(),
            date = today
        )
        assertNotNull(futureSummary)
        assertEquals(0L, futureSummary!!.currentTotalScaled)
        assertEquals(0, futureSummary.entryCount)
    }

    @Test
    fun timerStorePersistsStartPauseResumeAndStopAcrossInstances() {
        val store1 = HabitTimerStore(context)
        val start = store1.startOrResume(habitId = 42L, date = today, nowEpochMillis = 10_000L)
        assertTrue(start.isRunning)
        assertEquals(0L, start.accumulatedSeconds)

        // Simulate recreation with a new store instance 65s later.
        val store2 = HabitTimerStore(context)
        val readRunning = store2.read()!!
        assertEquals(42L, readRunning.habitId)
        assertEquals(today, readRunning.date)
        assertEquals(65L, readRunning.elapsedSecondsAt(75_000L))

        // Pause at 65s.
        val paused = store2.pause(75_000L)!!
        assertFalse(paused.isRunning)
        assertEquals(65L, paused.accumulatedSeconds)
        assertEquals(65L, HabitTimerStore(context).read()!!.elapsedSecondsAt(200_000L))

        // Resume at 200s and stop at 230s -> 95s total.
        val resumed = HabitTimerStore(context).startOrResume(42L, today, 200_000L)
        assertTrue(resumed.isRunning)
        val stopped = HabitTimerStore(context).stopAndClear(230_000L)!!
        assertEquals(95L, stopped.accumulatedSeconds)
        assertNull(HabitTimerStore(context).read())
    }

    @Test
    fun backupV5RoundTripsProgressEntriesAndAcceptsLegacyV4Payloads() = runTest {
        val habitId = repository.createHabit(
            habitDraft(
                name = "Save Daily",
                trackingType = HabitTrackingType.NUMERIC,
                targetValueScaled = 500_000L,
                targetUnit = "₹",
                targetDescription = "Emergency fund",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
                ),
                icon = HabitIcon.STAR,
                color = HabitColor.EMERALD
            )
        )
        repository.addProgressEntry(habitId, today, 200_500L, "Morning transfer")
        repository.addProgressEntry(habitId, today, 300_000L, "Afternoon transfer")

        val backupManager = LocalBackupManager(
            context = context,
            database = database,
            habitRepository = repository,
            reminderScheduler = NoOpReminderScheduler(),
            currentDateProvider = AndroidCurrentDateProvider(context)
        )
        val payload = backupManager.buildBackupPayload()
        assertEquals(BackupPayload.CURRENT_DB_SCHEMA_VERSION, payload.dbSchemaVersion)
        assertEquals(2, payload.progressEntries.size)
        val encoded = BackupJsonCodec.encode(payload)
        val parsed = BackupJsonCodec.decodeAndValidate(encoded)
        assertTrue(parsed is BackupParseResult.Success)
        val decodedPayload = (parsed as BackupParseResult.Success).payload
        assertEquals(2, decodedPayload.progressEntries.size)
        assertEquals("₹", decodedPayload.habits.single().targetUnit)
        assertEquals(500_000L, decodedPayload.habits.single().targetValueScaled)

        // Restore v5 payload onto a fresh DB.
        val freshDb = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = HabitRepositoryImpl(freshDb)
            val freshManager = LocalBackupManager(
                context = context,
                database = freshDb,
                habitRepository = freshRepo,
                reminderScheduler = NoOpReminderScheduler(),
                currentDateProvider = AndroidCurrentDateProvider(context)
            )
            freshManager.restoreBackup(decodedPayload)
            val restoredHabit = freshRepo.getHabitById(habitId)!!
            assertEquals(HabitTrackingType.NUMERIC, restoredHabit.trackingType)
            assertEquals(500_000L, restoredHabit.targetValueScaled)
            assertEquals("₹", restoredHabit.targetUnit)
            assertEquals("Emergency fund", restoredHabit.targetDescription)
            val restoredEntries = freshRepo.observeProgressEntriesForHabitOnDate(habitId, today).first()
            assertEquals(2, restoredEntries.size)
            assertEquals(500_500L, restoredEntries.sumOf { it.valueScaled })
        } finally {
            freshDb.close()
        }

        // Legacy v4 backup without tracking fields or progressEntries must restore as STANDARD.
        val legacyJson = JSONObject(encoded).apply {
            put("dbSchemaVersion", 4)
            remove("progressEntries")
            val habitsArr = getJSONArray("habits")
            for (i in 0 until habitsArr.length()) {
                habitsArr.getJSONObject(i).apply {
                    remove("trackingType")
                    remove("targetValueScaled")
                    remove("targetUnit")
                    remove("targetDescription")
                }
            }
        }.toString()
        val legacyParsed = BackupJsonCodec.decodeAndValidate(legacyJson)
        assertTrue(legacyParsed is BackupParseResult.Success)
        val legacyHabit = (legacyParsed as BackupParseResult.Success).payload.habits.single()
        assertEquals("STANDARD", legacyHabit.trackingType)
        assertNull(legacyHabit.targetValueScaled)
        assertTrue(legacyParsed.payload.progressEntries.isEmpty())

        // Invalid progress entry (broken habitId FK) must be rejected without mutating DB.
        val invalidJson = JSONObject(encoded).apply {
            put(
                "progressEntries",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", 99L)
                        put("habitId", 888_888L)
                        put("dateEpochDay", today.toEpochDay())
                        put("valueScaled", 1_000L)
                        put("note", "bad fk")
                        put("createdAtEpochMillis", 1_767_000_000_000L)
                    }
                )
            )
        }.toString()
        val invalidParsed = BackupJsonCodec.decodeAndValidate(invalidJson)
        assertTrue(invalidParsed is BackupParseResult.Failure)
    }
}
