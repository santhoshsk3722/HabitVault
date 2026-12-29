package com.habitvault.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.reminder.ExactAlarmPromptStore
import com.habitvault.app.data.reminder.ReminderDeduplicationStore
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

private class RecordingScheduler : HabitReminderScheduler {
    val cancelled = mutableListOf<Long>()
    val rescheduled = mutableListOf<List<Habit>>()

    override fun scheduleReminder(habit: Habit) = Unit
    override fun cancelReminder(habitId: Long) {
        cancelled.add(habitId)
    }

    override fun rescheduleAll(habits: List<Habit>) {
        rescheduled.add(habits)
    }
}

private class StaticDateProvider(date: LocalDate) : CurrentDateProvider {
    private val state = MutableStateFlow(date)
    override val currentDate: StateFlow<LocalDate> = state
    var refreshCount = 0

    override fun refreshNow() {
        refreshCount++
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LocalBackupManagerTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var scheduler: RecordingScheduler
    private lateinit var dateProvider: StaticDateProvider
    private lateinit var promptStore: ExactAlarmPromptStore
    private lateinit var dedupStore: ReminderDeduplicationStore
    private lateinit var manager: LocalBackupManager

    private val today = LocalDate.of(2026, 12, 29)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(database)
        scheduler = RecordingScheduler()
        dateProvider = StaticDateProvider(today)
        promptStore = ExactAlarmPromptStore(context)
        dedupStore = ReminderDeduplicationStore(context)
        promptStore.setPrompted(false)
        dedupStore.clearAll()

        manager = LocalBackupManager(
            context = context,
            database = database,
            habitRepository = repository,
            reminderScheduler = scheduler,
            currentDateProvider = dateProvider,
            exactAlarmPromptStore = promptStore,
            dedupStore = dedupStore,
            nowEpochMillis = { 1_767_000_000_000L }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exportAndRestorePreservesArchivedHabitsCategoriesLogsAndReschedulesReminders() = runTest {
        // Seed initial state (custom category + active habit with reminder + archived habit + logs + prefs)
        database.habitCategoryDao().insert(
            HabitCategoryEntity(id = 10L, name = "Mind", iconKey = "moon", colorKey = "indigo", sortOrder = 0)
        )
        database.habitDao().insertAll(
            listOf(
                HabitEntity(
                    id = 101L,
                    name = "Meditate",
                    description = "15 mins",
                    isArchived = false,
                    createdAtEpochMillis = 1_766_900_000_000L,
                    categoryId = 10L,
                    iconKey = "moon",
                    colorKey = "indigo",
                    frequencyType = "DAILY",
                    weekdaysMask = 127,
                    weeklyTargetCount = 7,
                    reminderMinutesOfDay = 8 * 60,
                    startDateEpochDay = today.minusDays(5).toEpochDay()
                ),
                HabitEntity(
                    id = 102L,
                    name = "Legacy habit",
                    description = "Archived",
                    isArchived = true,
                    createdAtEpochMillis = 1_766_800_000_000L,
                    categoryId = 10L,
                    iconKey = "star",
                    colorKey = "slate",
                    frequencyType = "DAILY",
                    weekdaysMask = 127,
                    weeklyTargetCount = 7,
                    reminderMinutesOfDay = 9 * 60,
                    startDateEpochDay = today.minusDays(20).toEpochDay()
                )
            )
        )
        database.habitCompletionLogDao().insertAll(
            listOf(
                HabitCompletionLogEntity(
                    id = 501L,
                    habitId = 101L,
                    dateEpochDay = today.toEpochDay(),
                    completedAtEpochMillis = 1_766_999_000_000L
                ),
                HabitCompletionLogEntity(
                    id = 502L,
                    habitId = 102L,
                    dateEpochDay = today.minusDays(15).toEpochDay(),
                    completedAtEpochMillis = 1_766_850_000_000L
                )
            )
        )
        promptStore.setPrompted(true)
        dedupStore.markSentForDate(101L, today)

        // Export backup payload.
        val exported = manager.buildBackupPayload()
        assertEquals(1, exported.categories.size)
        assertEquals(2, exported.habits.size)
        assertEquals(1, exported.habits.count { it.isArchived })
        assertEquals(2, exported.completionLogs.size)

        // Replace live database with completely different data (simulating pre-restore state).
        database.habitCompletionLogDao().deleteAll()
        database.habitDao().deleteAll()
        database.habitCategoryDao().deleteAll()
        database.habitCategoryDao().insert(
            HabitCategoryEntity(id = 99L, name = "Temp", iconKey = "check", colorKey = "teal", sortOrder = 0)
        )
        database.habitDao().insert(
            HabitEntity(
                id = 999L,
                name = "Stale habit",
                description = "",
                isArchived = false,
                createdAtEpochMillis = 1_767_000_000_000L,
                categoryId = 99L,
                iconKey = "check",
                colorKey = "teal",
                frequencyType = "DAILY",
                weekdaysMask = 127,
                weeklyTargetCount = 7,
                reminderMinutesOfDay = 10 * 60,
                startDateEpochDay = today.toEpochDay()
            )
        )
        promptStore.setPrompted(false)
        dedupStore.clearAll()

        // Restore backup.
        val summary = manager.restoreBackup(exported)
        assertEquals(1, summary.categoryCount)
        assertEquals(2, summary.habitCount)
        assertEquals(1, summary.archivedHabitCount)
        assertEquals(2, summary.completionLogCount)

        // Verify DB contents match original backup exactly.
        val restoredCats = database.habitCategoryDao().getAllCategories()
        assertEquals(listOf("Mind"), restoredCats.map { it.name })
        val restoredHabits = database.habitDao().getAllHabits()
        assertEquals(setOf(101L, 102L), restoredHabits.map { it.id }.toSet())
        assertTrue(restoredHabits.first { it.id == 102L }.isArchived)
        val restoredLogs = database.habitCompletionLogDao().getAllLogs()
        assertEquals(setOf(501L, 502L), restoredLogs.map { it.id }.toSet())

        // Verify stale alarm 999 was cancelled and only active habit 101 is rescheduled.
        assertTrue(999L in scheduler.cancelled)
        assertEquals(1, scheduler.rescheduled.size)
        assertEquals(listOf(101L), scheduler.rescheduled.first().map { it.id })
        assertTrue(promptStore.hasPrompted())
        assertTrue(dedupStore.hasSentForDate(101L, today))
        assertFalse(dedupStore.hasSentForDate(102L, today))
        assertEquals(1, dateProvider.refreshCount)
    }

    @Test
    fun staleDedupEntriesFromPreviousDayAreClearedOnRestore() = runTest {
        database.habitCategoryDao().insert(
            HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "teal", sortOrder = 0)
        )
        database.habitDao().insert(
            HabitEntity(
                id = 5L,
                name = "Stretch",
                description = "",
                isArchived = false,
                createdAtEpochMillis = 0L,
                categoryId = 1L,
                iconKey = "check",
                colorKey = "teal",
                frequencyType = "DAILY",
                weekdaysMask = 127,
                weeklyTargetCount = 7,
                reminderMinutesOfDay = null,
                startDateEpochDay = today.toEpochDay()
            )
        )
        val yesterdayPayload = manager.buildBackupPayload().let { payload ->
            payload.copy(
                preferences = payload.preferences.copy(
                    reminderDedupEpochDay = today.minusDays(1).toEpochDay(),
                    reminderDedupHabitIds = setOf(5L)
                )
            )
        }
        dedupStore.markSentForDate(5L, today)

        manager.restoreBackup(yesterdayPayload)
        assertFalse(dedupStore.hasSentForDate(5L, today))
    }

    @Test
    fun invalidRestoreLeavesExistingDatabaseUntouched() = runTest {
        database.habitCategoryDao().insert(
            HabitCategoryEntity(id = 1L, name = "Keep Me", iconKey = "check", colorKey = "teal", sortOrder = 0)
        )
        val valid = manager.buildBackupPayload()
        val broken = valid.copy(
            habits = listOf(
                com.habitvault.app.domain.backup.BackupHabit(
                    id = 55L,
                    name = "Orphan",
                    description = "",
                    isArchived = false,
                    createdAtEpochMillis = 0L,
                    categoryId = 999L, // invalid FK
                    iconKey = "check",
                    colorKey = "teal",
                    frequencyType = "DAILY",
                    weekdaysMask = 127,
                    weeklyTargetCount = 7,
                    reminderMinutesOfDay = null,
                    startDateEpochDay = today.toEpochDay()
                )
            )
        )

        var threw = false
        try {
            manager.restoreBackup(broken)
        } catch (_: IllegalArgumentException) {
            threw = true
        }

        assertTrue(threw)
        assertEquals(listOf("Keep Me"), database.habitCategoryDao().getAllCategories().map { it.name })
        assertTrue(scheduler.cancelled.isEmpty())
    }
}
