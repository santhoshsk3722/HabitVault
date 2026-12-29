package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.ReminderDeduplicationStore
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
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
import java.time.LocalTime

private class FakeReminderScheduler : HabitReminderScheduler {
    val scheduled = mutableListOf<Habit>()
    val cancelled = mutableListOf<Long>()

    override fun scheduleReminder(habit: Habit) {
        scheduled.add(habit)
    }

    override fun cancelReminder(habitId: Long) {
        cancelled.add(habitId)
    }

    override fun rescheduleAll(habits: List<Habit>) {
        habits.forEach { if (it.reminderTime != null && !it.isArchived) scheduleReminder(it) else cancelReminder(it.id) }
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ReminderSchedulingAndDedupTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var scheduler: FakeReminderScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(database)
        scheduler = FakeReminderScheduler()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createEditDisableAndDeleteSyncReminders() = runTest {
        val saveUseCase = SaveHabitUseCase(repository, scheduler)
        val deleteUseCase = DeleteHabitUseCase(repository, scheduler)

        val baseDraft = HabitDraft(
            name = "Meditate",
            description = "10 min breathing",
            categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
            icon = HabitIcon.MOON,
            color = HabitColor.TEAL,
            frequency = HabitFrequency(),
            reminderTime = LocalTime.of(7, 30),
            startDate = LocalDate.of(2026, 12, 29)
        )

        val createResult = saveUseCase(baseDraft) as SaveHabitResult.Success
        val habitId = createResult.habitId
        assertEquals(1, scheduler.scheduled.size)
        assertEquals(LocalTime.of(7, 30), scheduler.scheduled.last().reminderTime)

        // Edit reminder time -> reschedules with new time.
        saveUseCase(baseDraft.copy(reminderTime = LocalTime.of(20, 15)), editingHabitId = habitId)
        assertEquals(2, scheduler.scheduled.size)
        assertEquals(LocalTime.of(20, 15), scheduler.scheduled.last().reminderTime)

        // Disable reminder -> cancels alarm.
        saveUseCase(baseDraft.copy(reminderTime = null), editingHabitId = habitId)
        assertEquals(listOf(habitId), scheduler.cancelled)

        // Re-enable then delete habit -> cancels alarm.
        saveUseCase(baseDraft.copy(reminderTime = LocalTime.of(8, 0)), editingHabitId = habitId)
        deleteUseCase(habitId)
        assertEquals(listOf(habitId, habitId), scheduler.cancelled)
    }

    @Test
    fun deduplicationStorePreventsDuplicateSameDayNotifications() {
        val store = ReminderDeduplicationStore(context)
        val day1 = LocalDate.of(2026, 12, 29)
        val day2 = day1.plusDays(1)

        assertFalse(store.hasSentForDate(5L, day1))
        store.markSentForDate(5L, day1)
        assertTrue(store.hasSentForDate(5L, day1))
        assertFalse(store.hasSentForDate(5L, day2))

        store.clear(5L)
        assertFalse(store.hasSentForDate(5L, day1))
    }
}
