package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.AnalyticsOverview
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.ArchivedHabitSummary
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitAnalytics
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.PeriodCompletionMetrics
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.roundToInt

object HabitAnalyticsCalculator {

    const val DEFAULT_CONSISTENCY_LOOKBACK_DAYS: Int = 30

    /**
     * Converts an [Instant] into the calendar [LocalDate] for the given [zoneId].
     */
    fun localDateForInstant(instant: Instant, zoneId: ZoneId): LocalDate =
        instant.atZone(zoneId).toLocalDate()

    fun periodBounds(periodType: AnalyticsPeriodType, anchorDate: LocalDate): Pair<LocalDate, LocalDate> =
        when (periodType) {
            AnalyticsPeriodType.WEEK -> {
                val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                start to start.plusDays(6)
            }
            AnalyticsPeriodType.MONTH -> {
                val ym = YearMonth.from(anchorDate)
                ym.atDay(1) to ym.atEndOfMonth()
            }
        }

    fun calculateExpectedCount(
        habit: Habit,
        windowStart: LocalDate,
        windowEnd: LocalDate,
        today: LocalDate
    ): Int {
        if (habit.isArchived) return 0
        val effectiveStart = maxOf(windowStart, habit.startDate)
        val effectiveEnd = minOf(windowEnd, today)
        if (effectiveStart.isAfter(effectiveEnd)) return 0

        return when (habit.frequency.type) {
            HabitFrequencyType.DAILY ->
                (ChronoUnit.DAYS.between(effectiveStart, effectiveEnd) + 1L).toInt()

            HabitFrequencyType.SELECTED_WEEKDAYS -> {
                if (habit.frequency.selectedDays.isEmpty()) return 0
                var count = 0
                var cursor = effectiveStart
                while (!cursor.isAfter(effectiveEnd)) {
                    if (cursor.dayOfWeek in habit.frequency.selectedDays) {
                        count++
                    }
                    cursor = cursor.plusDays(1)
                }
                count
            }

            HabitFrequencyType.CUSTOM_WEEKLY -> {
                val target = habit.frequency.weeklyTargetCount.coerceIn(1, 7)
                var totalExpected = 0
                var weekStart = effectiveStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                while (!weekStart.isAfter(effectiveEnd)) {
                    val weekEnd = weekStart.plusDays(6)
                    val sliceStart = maxOf(weekStart, effectiveStart)
                    val sliceEnd = minOf(weekEnd, effectiveEnd)
                    val sliceDays = (ChronoUnit.DAYS.between(sliceStart, sliceEnd) + 1L).toInt()
                    val sliceExpected = if (sliceDays == 7) {
                        target
                    } else {
                        ceil(target * sliceDays / 7.0).toInt().coerceIn(1, sliceDays)
                    }
                    totalExpected += sliceExpected
                    weekStart = weekStart.plusWeeks(1)
                }
                totalExpected
            }
        }
    }

    fun calculatePeriodMetrics(
        habit: Habit,
        completedDates: Set<LocalDate>,
        periodStart: LocalDate,
        periodEnd: LocalDate,
        today: LocalDate
    ): PeriodCompletionMetrics {
        val effectiveStart = maxOf(periodStart, habit.startDate)
        val effectiveEnd = minOf(periodEnd, today)
        if (effectiveStart.isAfter(effectiveEnd)) {
            return PeriodCompletionMetrics(
                periodStart = periodStart,
                periodEnd = periodEnd,
                effectiveEnd = null,
                completedCount = 0,
                cappedCompletedCount = 0,
                expectedCount = 0,
                completionPercent = null
            )
        }

        val completedCount = completedDates.count { date ->
            !date.isBefore(effectiveStart) && !date.isAfter(effectiveEnd)
        }
        val expectedCount = calculateExpectedCount(
            habit = habit,
            windowStart = periodStart,
            windowEnd = periodEnd,
            today = today
        )
        val cappedCompleted = if (expectedCount == 0) 0 else minOf(completedCount, expectedCount)
        val percent = if (expectedCount == 0) {
            null
        } else {
            ((cappedCompleted * 100f) / expectedCount).roundToInt().coerceIn(0, 100)
        }

        return PeriodCompletionMetrics(
            periodStart = periodStart,
            periodEnd = periodEnd,
            effectiveEnd = effectiveEnd,
            completedCount = completedCount,
            cappedCompletedCount = cappedCompleted,
            expectedCount = expectedCount,
            completionPercent = percent
        )
    }

    fun calculateConsistencyPercent(
        habit: Habit,
        completedDates: Set<LocalDate>,
        today: LocalDate,
        lookbackDays: Int = DEFAULT_CONSISTENCY_LOOKBACK_DAYS
    ): Int? {
        if (habit.isArchived || lookbackDays <= 0) return null
        val windowStart = today.minusDays(lookbackDays - 1L)
        return calculatePeriodMetrics(
            habit = habit,
            completedDates = completedDates,
            periodStart = windowStart,
            periodEnd = today,
            today = today
        ).completionPercent
    }

    fun calculateOverview(
        habits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        periodType: AnalyticsPeriodType,
        anchorDate: LocalDate,
        today: LocalDate,
        consistencyLookbackDays: Int = DEFAULT_CONSISTENCY_LOOKBACK_DAYS
    ): AnalyticsOverview {
        val (periodStart, periodEnd) = periodBounds(periodType, anchorDate)
        val activeHabits = habits.filter { !it.isArchived }
        val archivedHabits = habits.filter { it.isArchived }

        val consistencyWindowStart = today.minusDays((consistencyLookbackDays - 1).coerceAtLeast(0).toLong())

        var totalPeriodCompleted = 0
        var totalPeriodCapped = 0
        var totalPeriodExpected = 0
        var totalConsistencyCapped = 0
        var totalConsistencyExpected = 0

        val habitAnalyticsList = activeHabits.map { habit ->
            val rawDates = completedDatesByHabit[habit.id].orEmpty()
            val validDates = rawDates.filterTo(mutableSetOf()) { date ->
                !date.isBefore(habit.startDate) && !date.isAfter(today)
            }

            val periodMetrics = calculatePeriodMetrics(
                habit = habit,
                completedDates = validDates,
                periodStart = periodStart,
                periodEnd = periodEnd,
                today = today
            )
            val consistencyMetrics = calculatePeriodMetrics(
                habit = habit,
                completedDates = validDates,
                periodStart = consistencyWindowStart,
                periodEnd = today,
                today = today
            )

            totalPeriodCompleted += periodMetrics.completedCount
            totalPeriodCapped += periodMetrics.cappedCompletedCount
            totalPeriodExpected += periodMetrics.expectedCount
            totalConsistencyCapped += consistencyMetrics.cappedCompletedCount
            totalConsistencyExpected += consistencyMetrics.expectedCount

            HabitAnalytics(
                habit = habit,
                periodMetrics = periodMetrics,
                consistency30DayPercent = consistencyMetrics.completionPercent,
                currentStreak = HabitStreakCalculator.calculateCurrentStreak(habit, validDates, today),
                longestStreak = HabitStreakCalculator.calculateLongestStreak(habit, validDates, today),
                totalValidCompletions = validDates.size,
                weeklyHistory = HabitStreakCalculator.buildWeeklyHistory(habit, validDates, today)
            )
        }

        val archivedSummaries = archivedHabits.map { habit ->
            val validDates = completedDatesByHabit[habit.id].orEmpty().filterTo(mutableSetOf()) { date ->
                !date.isBefore(habit.startDate) && !date.isAfter(today)
            }
            ArchivedHabitSummary(
                habit = habit,
                totalValidCompletions = validDates.size,
                longestStreak = HabitStreakCalculator.calculateLongestStreak(habit, validDates, today)
            )
        }

        val periodPercent = if (totalPeriodExpected == 0) {
            null
        } else {
            ((totalPeriodCapped * 100f) / totalPeriodExpected).roundToInt().coerceIn(0, 100)
        }

        val overallConsistency = if (totalConsistencyExpected == 0) {
            null
        } else {
            ((totalConsistencyCapped * 100f) / totalConsistencyExpected).roundToInt().coerceIn(0, 100)
        }

        return AnalyticsOverview(
            periodType = periodType,
            periodStart = periodStart,
            periodEnd = periodEnd,
            today = today,
            activeHabitCount = activeHabits.size,
            archivedHabitCount = archivedHabits.size,
            totalPeriodCompletions = totalPeriodCompleted,
            totalPeriodExpected = totalPeriodExpected,
            periodCompletionPercent = periodPercent,
            overallConsistencyPercent = overallConsistency,
            bestCurrentStreak = habitAnalyticsList.maxOfOrNull { it.currentStreak } ?: 0,
            bestLongestStreak = habitAnalyticsList.maxOfOrNull { it.longestStreak } ?: 0,
            habitAnalytics = habitAnalyticsList,
            archivedHabits = archivedSummaries
        )
    }
}
