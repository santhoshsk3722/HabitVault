package com.habitvault.app.domain.model

import java.time.LocalDate

enum class DayCompletionStatus {
    COMPLETED,
    MISSED,
    SCHEDULED,
    UNSCHEDULED,
    BEFORE_START,
    FUTURE
}

data class WeeklyDayStatus(
    val date: LocalDate,
    val status: DayCompletionStatus
)

data class HabitWithProgress(
    val habit: Habit,
    val isCompletedOnSelectedDate: Boolean,
    val currentStreak: Int,
    val longestStreak: Int,
    val weeklyHistory: List<WeeklyDayStatus>,
    val completedThisWeek: Int,
    val isScheduledOnSelectedDate: Boolean,
    val measurableProgress: MeasurableProgressSummary? = null,
    val entriesOnSelectedDate: List<HabitProgressEntry> = emptyList()
)

data class DailyProgressSummary(
    val date: LocalDate,
    val totalActiveHabits: Int,
    val scheduledTodayCount: Int,
    val completedTodayCount: Int,
    val completionPercent: Int
)
