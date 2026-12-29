package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.DayCompletionStatus
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.domain.model.WeeklyDayStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

object HabitStreakCalculator {

    fun calculateDailyProgress(
        date: LocalDate,
        habits: List<Habit>,
        completedHabitIdsOnDate: Set<Long>
    ): DailyProgressSummary {
        val activeHabits = habits.filter { !it.isArchived }
        val scheduledHabits = activeHabits.filter { isEligibleOn(it, date) }
        val completedCount = scheduledHabits.count { it.id in completedHabitIdsOnDate }
        val percent = if (scheduledHabits.isEmpty()) {
            0
        } else {
            ((completedCount * 100f) / scheduledHabits.size).roundToInt().coerceIn(0, 100)
        }
        return DailyProgressSummary(
            date = date,
            totalActiveHabits = activeHabits.size,
            scheduledTodayCount = scheduledHabits.size,
            completedTodayCount = completedCount,
            completionPercent = percent
        )
    }

    fun calculateHabitWithProgress(
        habit: Habit,
        completedDates: Set<LocalDate>,
        selectedDate: LocalDate
    ): HabitWithProgress {
        val weekStart = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = minOf(weekStart.plusDays(6), selectedDate)
        val completedThisWeek = if (weekEnd.isBefore(weekStart)) {
            0
        } else {
            completedDates.count { date ->
                !date.isBefore(weekStart) && !date.isAfter(weekEnd) && !date.isBefore(habit.startDate)
            }
        }

        return HabitWithProgress(
            habit = habit,
            isCompletedOnSelectedDate = selectedDate in completedDates,
            currentStreak = calculateCurrentStreak(habit, completedDates, selectedDate),
            longestStreak = calculateLongestStreak(habit, completedDates, selectedDate),
            weeklyHistory = buildWeeklyHistory(habit, completedDates, selectedDate),
            completedThisWeek = completedThisWeek,
            isScheduledOnSelectedDate = isEligibleOn(habit, selectedDate)
        )
    }

    fun calculateCurrentStreak(
        habit: Habit,
        completedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        if (referenceDate.isBefore(habit.startDate)) return 0
        val validDates = filterValidDates(completedDates, habit.startDate, referenceDate)
        if (validDates.isEmpty()) return 0

        return when (habit.frequency.type) {
            HabitFrequencyType.CUSTOM_WEEKLY ->
                calculateCurrentWeeklyStreak(habit, validDates, referenceDate)
            HabitFrequencyType.DAILY,
            HabitFrequencyType.SELECTED_WEEKDAYS ->
                calculateCurrentDayStreak(habit, validDates, referenceDate)
        }
    }

    fun calculateLongestStreak(
        habit: Habit,
        completedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        if (referenceDate.isBefore(habit.startDate)) return 0
        val validDates = filterValidDates(completedDates, habit.startDate, referenceDate)
        if (validDates.isEmpty()) return 0

        return when (habit.frequency.type) {
            HabitFrequencyType.CUSTOM_WEEKLY ->
                calculateLongestWeeklyStreak(habit, validDates, referenceDate)
            HabitFrequencyType.DAILY,
            HabitFrequencyType.SELECTED_WEEKDAYS ->
                calculateLongestDayStreak(habit, validDates, referenceDate)
        }
    }

    fun buildWeeklyHistory(
        habit: Habit,
        completedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): List<WeeklyDayStatus> {
        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L..6L).map { offset ->
            val date = monday.plusDays(offset)
            val status = when {
                date.isBefore(habit.startDate) ->
                    DayCompletionStatus.BEFORE_START
                date.isAfter(referenceDate) ->
                    DayCompletionStatus.FUTURE
                date in completedDates ->
                    DayCompletionStatus.COMPLETED
                habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY ->
                    if (date == referenceDate) DayCompletionStatus.SCHEDULED else DayCompletionStatus.UNSCHEDULED
                !habit.frequency.isScheduledOn(date) ->
                    DayCompletionStatus.UNSCHEDULED
                date == referenceDate ->
                    DayCompletionStatus.SCHEDULED
                else ->
                    DayCompletionStatus.MISSED
            }
            WeeklyDayStatus(date = date, status = status)
        }
    }

    private fun filterValidDates(
        completedDates: Set<LocalDate>,
        startDate: LocalDate,
        referenceDate: LocalDate
    ): Set<LocalDate> = completedDates.filterTo(mutableSetOf()) { date ->
        !date.isBefore(startDate) && !date.isAfter(referenceDate)
    }

    private fun isEligibleOn(habit: Habit, date: LocalDate): Boolean =
        !date.isBefore(habit.startDate) && habit.frequency.isScheduledOn(date)

    private fun calculateCurrentDayStreak(
        habit: Habit,
        validCompletedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        if (habit.frequency.type == HabitFrequencyType.SELECTED_WEEKDAYS &&
            habit.frequency.selectedDays.isEmpty()
        ) {
            return 0
        }

        var cursor = referenceDate
        // If referenceDate is scheduled but not yet checked off, allow yesterday's active streak to stand.
        if (habit.frequency.isScheduledOn(cursor) && cursor !in validCompletedDates) {
            cursor = cursor.minusDays(1)
        }

        var streak = 0
        while (!cursor.isBefore(habit.startDate)) {
            if (habit.frequency.isScheduledOn(cursor)) {
                if (cursor in validCompletedDates) {
                    streak++
                } else {
                    break
                }
            }
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun calculateLongestDayStreak(
        habit: Habit,
        validCompletedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        if (habit.frequency.type == HabitFrequencyType.SELECTED_WEEKDAYS &&
            habit.frequency.selectedDays.isEmpty()
        ) {
            return 0
        }

        var cursor = habit.startDate
        var current = 0
        var longest = 0

        while (!cursor.isAfter(referenceDate)) {
            if (habit.frequency.isScheduledOn(cursor)) {
                if (cursor in validCompletedDates) {
                    current++
                    if (current > longest) longest = current
                } else {
                    current = 0
                }
            }
            cursor = cursor.plusDays(1)
        }
        return longest
    }

    private fun calculateCurrentWeeklyStreak(
        habit: Habit,
        validCompletedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        val target = habit.frequency.weeklyTargetCount.coerceIn(1, 7)
        val startWeek = habit.startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val countsByWeek = validCompletedDates
            .groupingBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .eachCount()

        var weekCursor = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if ((countsByWeek[weekCursor] ?: 0) < target) {
            weekCursor = weekCursor.minusWeeks(1)
        }

        var streak = 0
        while (!weekCursor.isBefore(startWeek)) {
            if ((countsByWeek[weekCursor] ?: 0) >= target) {
                streak++
                weekCursor = weekCursor.minusWeeks(1)
            } else {
                break
            }
        }
        return streak
    }

    private fun calculateLongestWeeklyStreak(
        habit: Habit,
        validCompletedDates: Set<LocalDate>,
        referenceDate: LocalDate
    ): Int {
        val target = habit.frequency.weeklyTargetCount.coerceIn(1, 7)
        val startWeek = habit.startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val refWeek = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val countsByWeek = validCompletedDates
            .groupingBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .eachCount()

        var weekCursor = startWeek
        var current = 0
        var longest = 0
        while (!weekCursor.isAfter(refWeek)) {
            if ((countsByWeek[weekCursor] ?: 0) >= target) {
                current++
                if (current > longest) longest = current
            } else {
                current = 0
            }
            weekCursor = weekCursor.plusWeeks(1)
        }
        return longest
    }
}
