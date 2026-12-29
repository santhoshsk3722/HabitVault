package com.habitvault.app.domain.model

import java.time.LocalDate

enum class AnalyticsPeriodType {
    WEEK,
    MONTH
}

data class PeriodCompletionMetrics(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val effectiveEnd: LocalDate?,
    val completedCount: Int,
    val cappedCompletedCount: Int,
    val expectedCount: Int,
    val completionPercent: Int?
)

data class HabitAnalytics(
    val habit: Habit,
    val periodMetrics: PeriodCompletionMetrics,
    val consistency30DayPercent: Int?,
    val currentStreak: Int,
    val longestStreak: Int,
    val totalValidCompletions: Int,
    val weeklyHistory: List<WeeklyDayStatus>
)

data class ArchivedHabitSummary(
    val habit: Habit,
    val totalValidCompletions: Int,
    val longestStreak: Int
)

data class AnalyticsOverview(
    val periodType: AnalyticsPeriodType,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val today: LocalDate,
    val activeHabitCount: Int,
    val archivedHabitCount: Int,
    val totalPeriodCompletions: Int,
    val totalPeriodExpected: Int,
    val periodCompletionPercent: Int?,
    val overallConsistencyPercent: Int?,
    val bestCurrentStreak: Int,
    val bestLongestStreak: Int,
    val habitAnalytics: List<HabitAnalytics>,
    val archivedHabits: List<ArchivedHabitSummary>
)
