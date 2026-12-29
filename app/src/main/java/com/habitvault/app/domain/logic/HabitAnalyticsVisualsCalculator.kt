package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.AnalyticsOverview
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.AnalyticsVisualBundle
import com.habitvault.app.domain.model.CalendarDayCell
import com.habitvault.app.domain.model.CategoryAnalyticsItem
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.TrendBarPoint
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

object HabitAnalyticsVisualsCalculator {

    const val UNCATEGORIZED_LABEL = "Uncategorized"
    private val RangeDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

    fun buildVisualBundle(
        habits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        periodType: AnalyticsPeriodType,
        anchorDate: LocalDate,
        heatmapMonth: YearMonth,
        today: LocalDate
    ): AnalyticsVisualBundle {
        val overview = HabitAnalyticsCalculator.calculateOverview(
            habits = habits,
            completedDatesByHabit = completedDatesByHabit,
            periodType = periodType,
            anchorDate = anchorDate,
            today = today
        )
        val activeHabits = habits.filter { !it.isArchived }
        val trendPoints = buildTrendPoints(
            activeHabits = activeHabits,
            completedDatesByHabit = completedDatesByHabit,
            periodType = periodType,
            periodStart = overview.periodStart,
            periodEnd = overview.periodEnd,
            today = today
        )
        val calendarCells = buildCalendarMonthCells(
            activeHabits = activeHabits,
            completedDatesByHabit = completedDatesByHabit,
            month = heatmapMonth,
            today = today
        )
        val (categories, bestCategoryId) = buildCategoryBreakdown(overview)
        val currentMonth = YearMonth.from(today)

        return AnalyticsVisualBundle(
            overview = overview,
            trendPoints = trendPoints,
            heatmapMonth = heatmapMonth,
            calendarCells = calendarCells,
            canGoNextHeatmapMonth = heatmapMonth.isBefore(currentMonth),
            categoryBreakdown = categories,
            bestCategoryId = bestCategoryId
        )
    }

    fun buildTrendPoints(
        activeHabits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        periodType: AnalyticsPeriodType,
        periodStart: LocalDate,
        periodEnd: LocalDate,
        today: LocalDate
    ): List<TrendBarPoint> {
        val eligibleHabits = activeHabits.filter { !it.isArchived }
        return when (periodType) {
            AnalyticsPeriodType.WEEK -> buildDailyTrendPoints(
                eligibleHabits, completedDatesByHabit, periodStart, periodEnd, today
            )
            AnalyticsPeriodType.MONTH -> buildWeeklySlicesTrendPoints(
                eligibleHabits, completedDatesByHabit, periodStart, periodEnd, today
            )
        }
    }

    private fun buildDailyTrendPoints(
        activeHabits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        periodStart: LocalDate,
        periodEnd: LocalDate,
        today: LocalDate
    ): List<TrendBarPoint> {
        val points = mutableListOf<TrendBarPoint>()
        var cursor = periodStart
        while (!cursor.isAfter(periodEnd)) {
            val isFuture = cursor.isAfter(today)
            val label = cursor.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            val detail = cursor.format(RangeDateFormatter)
            if (isFuture) {
                points.add(
                    TrendBarPoint(
                        label = label,
                        detailLabel = detail,
                        periodStart = cursor,
                        periodEnd = cursor,
                        completedCount = 0,
                        cappedCompletedCount = 0,
                        expectedCount = 0,
                        completionPercent = null,
                        isFuture = true
                    )
                )
            } else {
                var completed = 0
                var capped = 0
                var expected = 0
                var flexibleCompleted = 0
                for (habit in activeHabits) {
                    val dates = completedDatesByHabit[habit.id].orEmpty()
                    if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
                        // Flexible weekly habits have no scheduled individual days, so never
                        // prorate their weekly target onto a daily bar as expected = 1.
                        if (!cursor.isBefore(habit.startDate) && cursor in dates) {
                            flexibleCompleted++
                        }
                    } else {
                        val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                            habit = habit,
                            completedDates = dates,
                            periodStart = cursor,
                            periodEnd = cursor,
                            today = today
                        )
                        completed += metrics.completedCount
                        capped += metrics.cappedCompletedCount
                        expected += metrics.expectedCount
                    }
                }
                val percent = if (expected == 0) {
                    null
                } else {
                    ((capped * 100f) / expected).roundToInt().coerceIn(0, 100)
                }
                points.add(
                    TrendBarPoint(
                        label = label,
                        detailLabel = detail,
                        periodStart = cursor,
                        periodEnd = cursor,
                        completedCount = completed,
                        cappedCompletedCount = capped,
                        expectedCount = expected,
                        completionPercent = percent,
                        isFuture = false,
                        flexibleCompletedCount = flexibleCompleted
                    )
                )
            }
            cursor = cursor.plusDays(1)
        }
        return points
    }

    private fun buildWeeklySlicesTrendPoints(
        activeHabits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
        today: LocalDate
    ): List<TrendBarPoint> {
        val points = mutableListOf<TrendBarPoint>()
        var weekStart = monthStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var weekIndex = 1
        while (!weekStart.isAfter(monthEnd)) {
            val sliceStart = maxOf(weekStart, monthStart)
            val sliceEnd = minOf(weekStart.plusDays(6), monthEnd)
            val isFuture = sliceStart.isAfter(today)
            val detail = "${sliceStart.format(RangeDateFormatter)}–${sliceEnd.format(RangeDateFormatter)}"
            if (isFuture) {
                points.add(
                    TrendBarPoint(
                        label = "W$weekIndex",
                        detailLabel = detail,
                        periodStart = sliceStart,
                        periodEnd = sliceEnd,
                        completedCount = 0,
                        cappedCompletedCount = 0,
                        expectedCount = 0,
                        completionPercent = null,
                        isFuture = true
                    )
                )
            } else {
                var completed = 0
                var capped = 0
                var expected = 0
                for (habit in activeHabits) {
                    val dates = completedDatesByHabit[habit.id].orEmpty()
                    val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                        habit = habit,
                        completedDates = dates,
                        periodStart = sliceStart,
                        periodEnd = sliceEnd,
                        today = today
                    )
                    completed += metrics.completedCount
                    capped += metrics.cappedCompletedCount
                    expected += metrics.expectedCount
                }
                val percent = if (expected == 0) {
                    null
                } else {
                    ((capped * 100f) / expected).roundToInt().coerceIn(0, 100)
                }
                points.add(
                    TrendBarPoint(
                        label = "W$weekIndex",
                        detailLabel = detail,
                        periodStart = sliceStart,
                        periodEnd = sliceEnd,
                        completedCount = completed,
                        cappedCompletedCount = capped,
                        expectedCount = expected,
                        completionPercent = percent,
                        isFuture = false
                    )
                )
            }
            weekStart = weekStart.plusWeeks(1)
            weekIndex++
        }
        return points
    }

    fun buildCalendarMonthCells(
        activeHabits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        month: YearMonth,
        today: LocalDate
    ): List<CalendarDayCell> {
        val eligibleHabits = activeHabits.filter { !it.isArchived }
        val earliestStart = eligibleHabits.minOfOrNull { it.startDate }

        val firstOfMonth = month.atDay(1)
        val lastOfMonth = month.atEndOfMonth()
        val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

        val cells = mutableListOf<CalendarDayCell>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val inMonth = YearMonth.from(cursor) == month
            val isFuture = cursor.isAfter(today)
            val isBeforeAllStarts = earliestStart == null || cursor.isBefore(earliestStart)

            if (isFuture || isBeforeAllStarts || eligibleHabits.isEmpty()) {
                cells.add(
                    CalendarDayCell(
                        date = cursor,
                        inCurrentMonth = inMonth,
                        completedCount = 0,
                        cappedCompletedCount = 0,
                        expectedCount = 0,
                        completionPercent = null,
                        intensityLevel = 0,
                        isFuture = isFuture,
                        isBeforeAllStarts = isBeforeAllStarts && !isFuture,
                        completedHabits = emptyList(),
                        missedHabits = emptyList(),
                        unscheduledHabits = emptyList()
                    )
                )
            } else {
                val completedHabits = mutableListOf<Habit>()
                val offDayCompletedHabits = mutableListOf<Habit>()
                val missedHabits = mutableListOf<Habit>()
                val unscheduledHabits = mutableListOf<Habit>()
                var expected = 0

                for (habit in eligibleHabits) {
                    if (cursor.isBefore(habit.startDate)) {
                        unscheduledHabits.add(habit)
                        continue
                    }
                    val dates = completedDatesByHabit[habit.id].orEmpty()
                    val isDone = cursor in dates
                    val isScheduled = habit.frequency.isScheduledOn(cursor)
                    when {
                        isDone && isScheduled -> {
                            completedHabits.add(habit)
                            expected++
                        }
                        isDone && !isScheduled -> {
                            // Preserve off-day completion visibly without inflating scheduled rate/intensity.
                            offDayCompletedHabits.add(habit)
                        }
                        isScheduled -> {
                            if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
                                // Flexible weekly habits aren't strictly "missed" on any single day.
                                unscheduledHabits.add(habit)
                            } else {
                                missedHabits.add(habit)
                                expected++
                            }
                        }
                        else -> unscheduledHabits.add(habit)
                    }
                }

                val capped = if (expected == 0) 0 else minOf(completedHabits.size, expected)
                val percent = if (expected == 0) {
                    null
                } else {
                    ((capped * 100f) / expected).roundToInt().coerceIn(0, 100)
                }
                val intensity = intensityLevelFor(percent, completedHabits.size)

                cells.add(
                    CalendarDayCell(
                        date = cursor,
                        inCurrentMonth = inMonth,
                        completedCount = completedHabits.size,
                        cappedCompletedCount = capped,
                        expectedCount = expected,
                        completionPercent = percent,
                        intensityLevel = intensity,
                        isFuture = false,
                        isBeforeAllStarts = false,
                        completedHabits = completedHabits,
                        missedHabits = missedHabits,
                        unscheduledHabits = unscheduledHabits,
                        offDayCompletedHabits = offDayCompletedHabits
                    )
                )
            }
            cursor = cursor.plusDays(1)
        }
        return cells
    }

    fun buildCategoryBreakdown(
        overview: AnalyticsOverview
    ): Pair<List<CategoryAnalyticsItem>, Long?> {
        if (overview.habitAnalytics.isEmpty()) return emptyList<CategoryAnalyticsItem>() to null

        val grouped = overview.habitAnalytics.groupBy { analytics ->
            val cleanName = analytics.habit.categoryName.trim()
            if (cleanName.isEmpty()) {
                -1L to UNCATEGORIZED_LABEL
            } else {
                analytics.habit.categoryId to cleanName
            }
        }

        val rawItems = grouped.map { (key, list) ->
            val (categoryId, categoryName) = key
            val completed = list.sumOf { it.periodMetrics.completedCount }
            val capped = list.sumOf { it.periodMetrics.cappedCompletedCount }
            val expected = list.sumOf { it.periodMetrics.expectedCount }
            val percent = if (expected == 0) {
                null
            } else {
                ((capped * 100f) / expected).roundToInt().coerceIn(0, 100)
            }
            CategoryAnalyticsItem(
                categoryId = categoryId,
                categoryName = categoryName,
                habitCount = list.size,
                completedCount = completed,
                cappedCompletedCount = capped,
                expectedCount = expected,
                completionPercent = percent,
                isBestPerforming = false
            )
        }

        // Only crown a best-performing category when at least one has positive completion progress.
        val bestCandidate = rawItems
            .filter { (it.completionPercent ?: 0) > 0 && it.expectedCount > 0 }
            .maxWithOrNull(
                compareBy<CategoryAnalyticsItem> { it.completionPercent ?: -1 }
                    .thenBy { it.cappedCompletedCount }
                    .thenByDescending { it.habitCount }
                    .thenBy { it.categoryName.lowercase(Locale.ROOT) }
            )

        val sorted = rawItems
            .map { item ->
                item.copy(isBestPerforming = bestCandidate != null && item.categoryId == bestCandidate.categoryId && item.categoryName == bestCandidate.categoryName)
            }
            .sortedWith(
                compareByDescending<CategoryAnalyticsItem> { it.completionPercent ?: -1 }
                    .thenByDescending { it.cappedCompletedCount }
                    .thenBy { it.categoryName.lowercase(Locale.ROOT) }
            )

        return sorted to bestCandidate?.categoryId
    }

    internal fun intensityLevelFor(completionPercent: Int?, completedCount: Int): Int {
        if (completedCount <= 0 || completionPercent == null || completionPercent <= 0) return 0
        return when {
            completionPercent < 34 -> 1
            completionPercent < 67 -> 2
            completionPercent < 100 -> 3
            else -> 4
        }
    }
}
