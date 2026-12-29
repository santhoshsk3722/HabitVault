package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import kotlinx.coroutines.flow.first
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

private class ArchiveRecordingScheduler : HabitReminderScheduler {
    val scheduledIds = mutableListOf<Long>()
    val cancelledIds = mutableListOf<Long>()

    override fun scheduleReminder(habit: Habit) {
        scheduledIds.add(habit.id)
    }

    override fun cancelReminder(habitId: Long) {
        cancelledIds.add(habitId)
    }

    override fun rescheduleAll(habits: List<Habit>) = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitArchiveBehaviorTest {

    private lateinit var context: Context
    private lateinit var database: HabitVaultDatabase
    private lateinit var repository: HabitRepositoryImpl
    private lateinit var scheduler: ArchiveRecordingScheduler
    private lateinit var archiveUseCase: SetHabitArchivedUseCase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .addCallback(HabitVaultDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = HabitRepositoryImpl(database)
        scheduler = ArchiveRecordingScheduler()
        archiveUseCase = SetHabitArchivedUseCase(repository, scheduler)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun archivingCancelsReminderPreservesHistoryAndUnarchivingRestoresBoth() = runTest {
        val date = LocalDate.of(2026, 12, 29)
        val habitId = repository.createHabit(
            HabitDraft(
                name = "Evening walk",
                description = "20 mins",
                categoryId = HabitVaultDatabase.DEFAULT_CATEGORY_ID,
                icon = HabitIcon.HEART,
                color = HabitColor.EMERALD,
                frequency = HabitFrequency(),
                reminderTime = LocalTime.of(19, 0),
                startDate = date.minusDays(3)
            )
        )
        repository.setHabitCompletion(habitId, date, completed = true)
        repository.setHabitCompletion(habitId, date.minusDays(1), completed = true)

        // Archive habit -> removed from active list, still in allHabits, reminder cancelled, logs intact.
        archiveUseCase(habitId, archived = true)
        assertTrue(repository.observeActiveHabits().first().isEmpty())
        val allAfterArchive = repository.observeAllHabits().first()
        assertEquals(1, allAfterArchive.size)
        assertTrue(allAfterArchive.first().isArchived)
        assertEquals(listOf(habitId), scheduler.cancelledIds)
        assertEquals(2, repository.observeAllCompletionLogs().first().size)

        // Unarchive habit -> returns to active list, logs intact, reminder rescheduled.
        archiveUseCase(habitId, archived = false)
        val activeAfterRestore = repository.observeActiveHabits().first()
        assertEquals(1, activeAfterRestore.size)
        assertFalse(activeAfterRestore.first().isArchived)
        assertEquals(listOf(habitId), scheduler.scheduledIds)
        assertEquals(2, repository.observeAllCompletionLogs().first().size)
    }
}
