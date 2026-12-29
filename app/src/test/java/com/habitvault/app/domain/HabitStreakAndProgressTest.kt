package com.habitvault.app.domain

import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.DayCompletionStatus
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitStreakAndProgressTest {

    private fun habit(
        id: Long = 1L,
        name: String = "Habit",
        frequency: HabitFrequency = HabitFrequency(),
        startDate: LocalDate = LocalDate.of(2026, 12, 1),
        isArchived: Boolean = false
    ): Habit = Habit(
        id = id,
        name = name,
        description = "",
        categoryId = 1L,
        categoryName = "General",
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = frequency,
        reminderTime = null,
        startDate = startDate,
        isArchived = isArchived,
        createdAtEpochMillis = 0L
    )

    @Test
    fun dailyProgressHandlesScheduledUnscheduledFutureStartAndArchived() {
        val tuesday = LocalDate.of(2026, 12, 29) // Tuesday
        val habits = listOf(
            habit(id = 1L, name = "Daily done"),
            habit(id = 2L, name = "Daily pending"),
            habit(
                id = 3L,
                name = "Mon/Wed/Fri only",
                frequency = HabitFrequency(
                    type = HabitFrequencyType.SELECTED_WEEKDAYS,
                    selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    weeklyTargetCount = 3
                )
            ),
            habit(id = 4L, name = "Starts tomorrow", startDate = tuesday.plusDays(1)),
            habit(id = 5L, name = "Archived", isArchived = true)
        )

        val summary = HabitStreakCalculator.calculateDailyProgress(
            date = tuesday,
            habits = habits,
            completedHabitIdsOnDate = setOf(1L, 3L)
        )

        assertEquals(4, summary.totalActiveHabits)
        assertEquals(2, summary.scheduledTodayCount)
        assertEquals(1, summary.completedTodayCount)
        assertEquals(50, summary.completionPercent)
    }

    @Test
    fun dailyProgressReturnsZeroWhenNothingScheduled() {
        val summary = HabitStreakCalculator.calculateDailyProgress(
            date = LocalDate.of(2026, 12, 29),
            habits = emptyList(),
            completedHabitIdsOnDate = emptySet()
        )
        assertEquals(0, summary.totalActiveHabits)
        assertEquals(0, summary.scheduledTodayCount)
        assertEquals(0, summary.completedTodayCount)
        assertEquals(0, summary.completionPercent)
    }

    @Test
    fun dailyStreakCalculatesCurrentAndLongestWithGapAndPendingToday() {
        val start = LocalDate.of(2026, 12, 1)
        val daily = habit(startDate = start)
        val ref = LocalDate.of(2026, 12, 10)

        // Longest run: Dec 1-4 (4 days). Gap on Dec 5. Current run: Dec 8-9 (2 days), Dec 10 pending.
        val completed = setOf(
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 2),
            LocalDate.of(2026, 12, 3),
            LocalDate.of(2026, 12, 4),
            LocalDate.of(2026, 12, 8),
            LocalDate.of(2026, 12, 9)
        )

        assertEquals(2, HabitStreakCalculator.calculateCurrentStreak(daily, completed, ref))
        assertEquals(4, HabitStreakCalculator.calculateLongestStreak(daily, completed, ref))
    }

    @Test
    fun dailyStreakBreaksAfterMissedYesterday() {
        val daily = habit(startDate = LocalDate.of(2026, 12, 1))
        val completed = setOf(
            LocalDate.of(2026, 12, 5),
            LocalDate.of(2026, 12, 6),
            LocalDate.of(2026, 12, 7)
        )
        val ref = LocalDate.of(2026, 12, 9) // Dec 8 missed, Dec 9 pending

        assertEquals(0, HabitStreakCalculator.calculateCurrentStreak(daily, completed, ref))
        assertEquals(3, HabitStreakCalculator.calculateLongestStreak(daily, completed, ref))
    }

    @Test
    fun selectedWeekdaysStreakIgnoresUnscheduledDays() {
        val mwf = habit(
            startDate = LocalDate.of(2026, 12, 14), // Monday
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )
        val completed = setOf(
            LocalDate.of(2026, 12, 14), // Mon
            LocalDate.of(2026, 12, 16), // Wed
            LocalDate.of(2026, 12, 18), // Fri
            LocalDate.of(2026, 12, 21)  // Mon
        )
        val tuesdayAfter = LocalDate.of(2026, 12, 22)

        assertEquals(4, HabitStreakCalculator.calculateCurrentStreak(mwf, completed, tuesdayAfter))
        assertEquals(4, HabitStreakCalculator.calculateLongestStreak(mwf, completed, tuesdayAfter))
    }

    @Test
    fun customWeeklyStreakCountsConsecutiveWeeksMeetingTarget() {
        val weekly = habit(
            startDate = LocalDate.of(2026, 12, 7), // Monday week 1
            frequency = HabitFrequency(
                type = HabitFrequencyType.CUSTOM_WEEKLY,
                weeklyTargetCount = 3
            )
        )
        val completed = setOf(
            // Week 1 (Dec 7-13): 3 completions -> met
            LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 9),
            LocalDate.of(2026, 12, 12),
            // Week 2 (Dec 14-20): 3 completions -> met
            LocalDate.of(2026, 12, 14),
            LocalDate.of(2026, 12, 16),
            LocalDate.of(2026, 12, 18),
            // Week 3 (Dec 21-27): 1 completion so far (mid-week Dec 23)
            LocalDate.of(2026, 12, 22)
        )

        val wednesdayWeek3 = LocalDate.of(2026, 12, 23)
        assertEquals(2, HabitStreakCalculator.calculateCurrentStreak(weekly, completed, wednesdayWeek3))
        assertEquals(2, HabitStreakCalculator.calculateLongestStreak(weekly, completed, wednesdayWeek3))
    }

    @Test
    fun weeklyHistoryReflectsStatusesAccurately() {
        val refWednesday = LocalDate.of(2026, 12, 30) // Wed (Mon is Dec 28)
        val mwf = habit(
            startDate = LocalDate.of(2026, 12, 28),
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )
        val completed = setOf(LocalDate.of(2026, 12, 28)) // Monday only

        val history = HabitStreakCalculator.buildWeeklyHistory(mwf, completed, refWednesday)
        assertEquals(7, history.size)
        assertEquals(DayCompletionStatus.COMPLETED, history[0].status)   // Mon
        assertEquals(DayCompletionStatus.UNSCHEDULED, history[1].status) // Tue
        assertEquals(DayCompletionStatus.SCHEDULED, history[2].status)   // Wed (today)
        assertEquals(DayCompletionStatus.FUTURE, history[3].status)      // Thu
        assertEquals(DayCompletionStatus.FUTURE, history[4].status)      // Fri
    }

    @Test
    fun streaksAndWeeklyCountIgnoreFutureDatesBeyondReferenceDate() {
        val start = LocalDate.of(2026, 12, 28) // Monday
        val wednesday = LocalDate.of(2026, 12, 30)
        val daily = habit(startDate = start)
        val completed = setOf(
            LocalDate.of(2026, 12, 28),
            LocalDate.of(2026, 12, 29),
            LocalDate.of(2026, 12, 30),
            LocalDate.of(2026, 12, 31), // future
            LocalDate.of(2027, 1, 1)    // future
        )

        val progress = HabitStreakCalculator.calculateHabitWithProgress(daily, completed, wednesday)
        assertEquals(3, progress.completedThisWeek)
        assertEquals(3, progress.currentStreak)
        assertEquals(3, progress.longestStreak)
        assertEquals(DayCompletionStatus.FUTURE, progress.weeklyHistory[3].status)
    }
}
