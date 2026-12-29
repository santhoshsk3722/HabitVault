package com.habitvault.app.domain.model

import java.time.LocalDate
import java.time.YearMonth

data class TrendBarPoint(
    val label: String,
    val detailLabel: String,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val completedCount: Int,
    val cappedCompletedCount: Int,
    val expectedCount: Int,
    val completionPercent: Int?,
    val isFuture: Boolean,
    val flexibleCompletedCount: Int = 0
)

data class CalendarDayCell(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
    val completedCount: Int,
    val cappedCompletedCount: Int,
    val expectedCount: Int,
    val completionPercent: Int?,
    val intensityLevel: Int, // 0 = none, 1..4 = low..full
    val isFuture: Boolean,
    val isBeforeAllStarts: Boolean,
    val completedHabits: List<Habit>,
    val missedHabits: List<Habit>,
    val unscheduledHabits: List<Habit>,
    val offDayCompletedHabits: List<Habit> = emptyList()
)

data class CategoryAnalyticsItem(
    val categoryId: Long,
    val categoryName: String,
    val habitCount: Int,
    val completedCount: Int,
    val cappedCompletedCount: Int,
    val expectedCount: Int,
    val completionPercent: Int?,
    val isBestPerforming: Boolean
)

data class AnalyticsVisualBundle(
    val overview: AnalyticsOverview,
    val trendPoints: List<TrendBarPoint>,
    val heatmapMonth: YearMonth,
    val calendarCells: List<CalendarDayCell>,
    val canGoNextHeatmapMonth: Boolean,
    val categoryBreakdown: List<CategoryAnalyticsItem>,
    val bestCategoryId: Long?
)
