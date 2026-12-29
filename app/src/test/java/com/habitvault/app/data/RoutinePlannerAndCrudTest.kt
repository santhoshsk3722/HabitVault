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
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.RoutinePlannerCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.model.RoutineTemplate
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.CompleteRoutineUseCase
import com.habitvault.app.domain.usecase.SaveRoutineResult
import com.habitvault.app.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger

private class StubReminderScheduler : HabitReminderScheduler {
    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) = Unit
    override fun rescheduleAll(habits: List<Habit>) = Unit
}

private class StaticRoutineDateProvider(date: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(date)
    override val currentDate: StateFlow<LocalDate> = state
    override fun refreshNow() = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoutinePlannerAndCrudTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var widgetRefreshes: AtomicInteger
    private val wednesday = LocalDate.of(2026, 3, 4) // Wednesday

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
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
        database.close()
    }

    @Test
    fun routineValidationCrudReorderAndSafeDeletePreserveHabitsAndReminders() = runTest {
        val saveRoutine = SaveRoutineUseCase(repository)

        // Blank name & identical start/end rejected
        val invalid = saveRoutine(
            HabitRoutineDraft(
                name = "   ",
                startTime = LocalTime.of(8, 0),
                endTime = LocalTime.of(8, 0)
            )
        )
        assertTrue(invalid is SaveRoutineResult.ValidationError)
        assertNotNull((invalid as SaveRoutineResult.ValidationError).nameError)
        assertNotNull(invalid.timeError)

        // Create from templates
        val morningTemplate = RoutineTemplate.BUILT_IN_TEMPLATES.first { it.key == "morning_productivity" }
        val morningId = (saveRoutine(morningTemplate.toDraft()) as SaveRoutineResult.Success).routineId
        val eveningTemplate = RoutineTemplate.BUILT_IN_TEMPLATES.first { it.key == "evening_wind_down" }
        val eveningId = (saveRoutine(eveningTemplate.toDraft()) as SaveRoutineResult.Success).routineId

        // Duplicate template name (case-insensitive) rejected
        val duplicate = saveRoutine(morningTemplate.toDraft().copy(name = "morning productivity"))
        assertTrue(duplicate is SaveRoutineResult.ValidationError)

        // Edit routine
        saveRoutine(
            morningTemplate.toDraft().copy(name = "Morning Focus", startTime = LocalTime.of(5, 30)),
            editingRoutineId = morningId
        )
        assertEquals("Morning Focus", repository.getRoutineById(morningId)?.name)

        // Reorder routines
        repository.reorderRoutines(listOf(eveningId, morningId))
        val reordered = repository.observeRoutines().first()
        assertEquals(listOf(eveningId, morningId), reordered.map { it.id })

        // Assign habit with reminder -> moving preserves reminder time
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Stretch",
                description = "",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.FLAME,
                color = HabitColor.CORAL,
                frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = LocalTime.of(7, 15),
                startDate = wednesday,
                routineId = morningId
            )
        )
        repository.assignHabitToRoutine(habitId, eveningId)
        val moved = repository.getHabitById(habitId)!!
        assertEquals(eveningId, moved.routineId)
        assertEquals(LocalTime.of(7, 15), moved.reminderTime)

        // Safe delete preserves habit as unassigned with reminder and history intact
        repository.setHabitCompletion(habitId, wednesday, completed = true)
        assertTrue(repository.deleteRoutineSafely(eveningId))
        val afterDelete = repository.getHabitById(habitId)!!
        assertNull(afterDelete.routineId)
        assertEquals(LocalTime.of(7, 15), afterDelete.reminderTime)
        assertTrue(repository.isHabitCompletedOnDate(habitId, wednesday))
    }

    @Test
    fun habitOrderingInsideRoutinePersistsAndCompleteRoutineRespectsEligibility() = runTest {
        val saveRoutine = SaveRoutineUseCase(repository)
        val routineId = (saveRoutine(
            HabitRoutineDraft(
                name = "Night Shift",
                icon = HabitIcon.MOON,
                color = HabitColor.INDIGO,
                startTime = LocalTime.of(22, 0),
                endTime = LocalTime.of(2, 0)
            )
        ) as SaveRoutineResult.Success).routineId

        val h1 = repository.createHabit(
            HabitDraft("Hydrate", "", 1L, HabitIcon.DROP, HabitColor.BLUE, HabitFrequency(), null, wednesday, routineId)
        )
        val h2 = repository.createHabit(
            HabitDraft("Journal", "", 1L, HabitIcon.BOOK, HabitColor.TEAL, HabitFrequency(), null, wednesday, routineId)
        )
        val hArchived = repository.createHabit(
            HabitDraft("Old", "", 1L, HabitIcon.CHECK, HabitColor.SLATE, HabitFrequency(), null, wednesday, routineId)
        )
        repository.setHabitArchived(hArchived, true)
        val hFuture = repository.createHabit(
            HabitDraft("Future", "", 1L, HabitIcon.STAR, HabitColor.AMBER, HabitFrequency(), null, wednesday.plusDays(1), routineId)
        )
        val hOffDay = repository.createHabit(
            HabitDraft(
                "Fri Only",
                "",
                1L,
                HabitIcon.BOLT,
                HabitColor.CORAL,
                HabitFrequency(HabitFrequencyType.SELECTED_WEEKDAYS, selectedDays = setOf(DayOfWeek.FRIDAY)),
                null,
                wednesday,
                routineId
            )
        )

        // Reorder h2 before h1
        repository.reorderHabitsInRoutine(routineId, listOf(h2, h1))
        val activeOrdered = repository.observeActiveHabits().first().filter { it.routineId == routineId }
        assertEquals(listOf(h2, h1), activeOrdered.take(2).map { it.id })

        // Pre-complete h1 so duplicate completion is skipped
        repository.setHabitCompletion(h1, wednesday, true)
        val notifiedCancelled = mutableListOf<Long>()
        val refreshesBefore = widgetRefreshes.get()

        val completeRoutine = CompleteRoutineUseCase(
            habitRepository = repository,
            currentDateProvider = StaticRoutineDateProvider(wednesday),
            onHabitCompletedToday = { notifiedCancelled.add(it) }
        )
        val newlyCompleted = completeRoutine(routineId, wednesday)
        assertEquals(listOf(h2), newlyCompleted)
        assertEquals(listOf(h2), notifiedCancelled)
        assertTrue(widgetRefreshes.get() > refreshesBefore)

        assertFalse(repository.isHabitCompletedOnDate(hArchived, wednesday))
        assertFalse(repository.isHabitCompletedOnDate(hFuture, wednesday))
        assertFalse(repository.isHabitCompletedOnDate(hOffDay, wednesday))
        assertEquals(2, repository.observeAllCompletionLogs().first().size)
    }

    @Test
    fun crossMidnightRoutineTimeWindowsAndAnalyticsConsistencyWorkCorrectly() = runTest {
        val morningId = repository.createRoutine(
            HabitRoutineDraft("Morning", "", HabitIcon.FLAME, HabitColor.AMBER, LocalTime.of(6, 0), LocalTime.of(9, 0))
        )
        val nightId = repository.createRoutine(
            HabitRoutineDraft("Late Night", "", HabitIcon.MOON, HabitColor.INDIGO, LocalTime.of(22, 0), LocalTime.of(2, 0))
        )
        val routines = repository.observeRoutines().first()
        val night = routines.first { it.id == nightId }
        assertTrue(night.crossesMidnight)
        assertTrue(night.containsTime(LocalTime.of(23, 30)))
        assertTrue(night.containsTime(LocalTime.of(1, 0)))
        assertFalse(night.containsTime(LocalTime.of(2, 0)))
        assertFalse(night.containsTime(LocalTime.of(12, 0)))

        val h1 = repository.createHabit(
            HabitDraft("Walk", "", 1L, HabitIcon.CHECK, HabitColor.TEAL, HabitFrequency(), null, wednesday, morningId)
        )
        val h2 = repository.createHabit(
            HabitDraft("Unassigned", "", 1L, HabitIcon.CHECK, HabitColor.BLUE, HabitFrequency(), null, wednesday, null)
        )
        repository.setHabitCompletion(h1, wednesday, true)

        val habits = repository.observeActiveHabits().first()
        val logs = mapOf(h1 to setOf(wednesday))
        val planner = RoutinePlannerCalculator.calculateDailyPlanner(
            date = wednesday,
            nowTime = LocalTime.of(23, 15),
            routines = routines,
            habits = habits,
            completedDatesByHabit = logs
        )
        assertEquals(nightId, planner.currentRoutine?.id)
        assertEquals(morningId, planner.upcomingRoutine?.id)
        assertEquals(1, planner.summary.completedTodayCount)
        assertEquals(2, planner.summary.scheduledTodayCount)
        assertEquals(1, planner.remainingScheduledCount)
        assertEquals(50, planner.summary.completionPercent)
        assertEquals(1, planner.unassignedGroup?.habits?.size)

        // Existing analytics unaffected by routine assignment
        val analyticsWithRoutines = HabitAnalyticsCalculator.calculateOverview(
            habits = habits,
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = wednesday,
            today = wednesday
        )
        val analyticsWithoutRoutines = HabitAnalyticsCalculator.calculateOverview(
            habits = habits.map { it.copy(routineId = null, routineName = null, routineSortOrder = 0) },
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = wednesday,
            today = wednesday
        )
        assertEquals(analyticsWithoutRoutines.periodCompletionPercent, analyticsWithRoutines.periodCompletionPercent)
        assertEquals(analyticsWithoutRoutines.totalPeriodCompletions, analyticsWithRoutines.totalPeriodCompletions)
        assertEquals(h2, planner.unassignedGroup?.habits?.single()?.habit?.id)
    }

    @Test
    fun backupRoundTripSupportsV4RoutinesLegacyV3AndRejectsInvalidRoutineReferences() = runTest {
        val dateProvider = AndroidCurrentDateProvider(
            context = null,
            nowProvider = { ZonedDateTime.of(2026, 3, 4, 12, 0, 0, 0, ZoneId.of("UTC")) }
        )
        val backupManager = LocalBackupManager(
            context = context,
            database = database,
            habitRepository = repository,
            reminderScheduler = StubReminderScheduler(),
            currentDateProvider = dateProvider
        )

        val routineId = repository.createRoutine(
            HabitRoutineDraft("Study", "Deep work", HabitIcon.BOOK, HabitColor.BLUE, LocalTime.of(9, 0), LocalTime.of(12, 0))
        )
        val habitId = repository.createHabit(
            HabitDraft("Read", "", 1L, HabitIcon.BOOK, HabitColor.TEAL, HabitFrequency(), null, wednesday, routineId)
        )
        repository.setHabitCompletion(habitId, wednesday, true)

        // Current schema round trip (preserves v4 routines and assignments)
        val currentPayload = backupManager.buildBackupPayload()
        assertEquals(com.habitvault.app.domain.backup.BackupPayload.CURRENT_DB_SCHEMA_VERSION, currentPayload.dbSchemaVersion)
        assertEquals(1, currentPayload.routines.size)
        val encodedCurrent = BackupJsonCodec.encode(currentPayload)
        val parsedCurrent = BackupJsonCodec.decodeAndValidate(encodedCurrent)
        assertTrue(parsedCurrent is BackupParseResult.Success)
        backupManager.restoreBackup((parsedCurrent as BackupParseResult.Success).payload)
        assertEquals(1, repository.observeRoutines().first().size)
        assertEquals(routineId, repository.getHabitById(habitId)?.routineId)

        // Legacy v3 backup (no routines array, no routineId field) restores cleanly
        val legacyV3Json = """
            {
              "format": "habitvault-backup",
              "backupVersion": 1,
              "dbSchemaVersion": 3,
              "exportedAtEpochMillis": 1000,
              "appVersionName": "0.27.1",
              "categories": [{"id": 1, "name": "General", "iconKey": "check", "colorKey": "slate", "sortOrder": 0}],
              "habits": [{
                "id": 5, "name": "Legacy Habit", "description": "", "isArchived": false,
                "createdAtEpochMillis": 1000, "categoryId": 1, "iconKey": "check", "colorKey": "teal",
                "frequencyType": "DAILY", "weekdaysMask": 127, "weeklyTargetCount": 7,
                "reminderMinutesOfDay": 480, "startDateEpochDay": ${wednesday.toEpochDay()}
              }],
              "completionLogs": []
            }
        """.trimIndent()
        val parsedLegacy = BackupJsonCodec.decodeAndValidate(legacyV3Json)
        assertTrue(parsedLegacy is BackupParseResult.Success)
        backupManager.restoreBackup((parsedLegacy as BackupParseResult.Success).payload)
        assertTrue(repository.observeRoutines().first().isEmpty())
        assertEquals("Legacy Habit", repository.getHabitById(5L)?.name)
        assertNull(repository.getHabitById(5L)?.routineId)

        // Invalid routine reference rejected without modifying live DB
        val invalidRoutineRefJson = legacyV3Json.replace(
            "\"startDateEpochDay\": ${wednesday.toEpochDay()}",
            "\"startDateEpochDay\": ${wednesday.toEpochDay()}, \"routineId\": 999"
        )
        val parsedInvalid = BackupJsonCodec.decodeAndValidate(invalidRoutineRefJson)
        assertTrue(parsedInvalid is BackupParseResult.Failure)
        assertEquals("Legacy Habit", repository.getHabitById(5L)?.name)
    }
}
