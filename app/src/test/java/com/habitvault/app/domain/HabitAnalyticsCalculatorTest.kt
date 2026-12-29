package com.habitvault.app.domain

import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HabitAnalyticsCalculatorTest {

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
    fun dailyWeeklyAndMonthlyMetricsExcludeBeforeStartAndFutureDates() {
        val today = LocalDate.of(2026, 12, 10) // Thursday
        val start = LocalDate.of(2026, 12, 5)  // Saturday
        val daily = habit(startDate = start)

        // Include one invalid pre-start date and one invalid future date.
        val completed = setOf(
            LocalDate.of(2026, 12, 4),  // before start -> ignored
            LocalDate.of(2026, 12, 5),  // Sat (valid)
            LocalDate.of(2026, 12, 7),  // Mon (valid)
            LocalDate.of(2026, 12, 8),  // Tue (valid)
            LocalDate.of(2026, 12, 10), // Thu today (valid)
            LocalDate.of(2026, 12, 12)  // future -> ignored
        )

        // Current week (Dec 7 Mon - Dec 13 Sun), clamped to today Dec 10 -> 4 elapsed days.
        val (weekStart, weekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, today)
        val weekMetrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
            daily, completed, weekStart, weekEnd, today
        )
        assertEquals(4, weekMetrics.expectedCount)
        assertEquals(3, weekMetrics.completedCount)
        assertEquals(75, weekMetrics.completionPercent)

        // Month (Dec 1 - Dec 31), clamped to [Dec 5, Dec 10] -> 6 elapsed days.
        val (monthStart, monthEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.MONTH, today)
        val monthMetrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
            daily, completed, monthStart, monthEnd, today
        )
        assertEquals(6, monthMetrics.expectedCount)
        assertEquals(4, monthMetrics.completedCount)
        assertEquals(67, monthMetrics.completionPercent)
    }

    @Test
    fun futureStartHabitReturnsNullPercentInsteadOfZero() {
        val today = LocalDate.of(2026, 12, 10)
        val futureHabit = habit(startDate = today.plusDays(5))

        val (weekStart, weekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, today)
        val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
            futureHabit, setOf(today.plusDays(5)), weekStart, weekEnd, today
        )

        assertEquals(0, metrics.expectedCount)
        assertEquals(0, metrics.completedCount)
        assertNull(metrics.completionPercent)
        assertNull(HabitAnalyticsCalculator.calculateConsistencyPercent(futureHabit, emptySet(), today))
    }

    @Test
    fun selectedWeekdaysCountsOnlyScheduledDays() {
        // December 2026: Mon/Wed/Fri between Dec 1 and Dec 14 (inclusive) = Dec 2, 4, 7, 9, 11, 14 -> 6 days.
        val today = LocalDate.of(2026, 12, 14)
        val mwf = habit(
            startDate = LocalDate.of(2026, 12, 1),
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )
        val completed = setOf(
            LocalDate.of(2026, 12, 2),
            LocalDate.of(2026, 12, 4),
            LocalDate.of(2026, 12, 9),
            LocalDate.of(2026, 12, 14)
        )

        val (monthStart, monthEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.MONTH, today)
        val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(mwf, completed, monthStart, monthEnd, today)
        assertEquals(6, metrics.expectedCount)
        assertEquals(4, metrics.completedCount)
        assertEquals(67, metrics.completionPercent)
    }

    @Test
    fun customWeeklyHandlesFullAndPartialWeeksAndCapsOverCompletion() {
        val weekly = habit(
            startDate = LocalDate.of(2026, 12, 14), // Monday
            frequency = HabitFrequency(
                type = HabitFrequencyType.CUSTOM_WEEKLY,
                weeklyTargetCount = 3
            )
        )

        // Full week Dec 14-20 completed 5 times (> target 3) -> capped at 3 (100%).
        val completed = setOf(
            LocalDate.of(2026, 12, 14),
            LocalDate.of(2026, 12, 15),
            LocalDate.of(2026, 12, 16),
            LocalDate.of(2026, 12, 17),
            LocalDate.of(2026, 12, 18)
        )
        val sundayFull = LocalDate.of(2026, 12, 20)
        val fullWeekMetrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
            weekly, completed, LocalDate.of(2026, 12, 14), sundayFull, sundayFull
        )
        assertEquals(3, fullWeekMetrics.expectedCount)
        assertEquals(5, fullWeekMetrics.completedCount)
        assertEquals(3, fullWeekMetrics.cappedCompletedCount)
        assertEquals(100, fullWeekMetrics.completionPercent)

        // Partial start stub (habit starts Sat Dec 19, evaluated Sun Dec 20 = 2 days): ceil(3*2/7)=1.
        val satStart = weekly.copy(startDate = LocalDate.of(2026, 12, 19))
        assertEquals(
            1,
            HabitAnalyticsCalculator.calculateExpectedCount(
                satStart,
                LocalDate.of(2026, 12, 14),
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 20)
            )
        )
    }

    @Test
    fun overviewExcludesArchivedHabitsFromActiveRatesAndPreventsOverCompletionMasking() {
        val today = LocalDate.of(2026, 12, 20) // Sunday of full week Dec 14-20
        val weekStart = LocalDate.of(2026, 12, 14)

        val flexible = habit(
            id = 1L,
            name = "Gym",
            startDate = weekStart,
            frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)
        )
        val daily = habit(id = 2L, name = "Read", startDate = weekStart)
        val archived = habit(id = 3L, name = "Old", startDate = LocalDate.of(2026, 12, 1), isArchived = true)

        val logs = mapOf(
            // Flexible: 6 completions vs 3 target -> capped to 3.
            1L to (0L..5L).map { weekStart.plusDays(it) }.toSet(),
            // Daily: 0 completions vs 7 expected.
            2L to emptySet(),
            // Archived: 5 historical completions -> excluded from active stats!
            3L to (1L..5L).map { LocalDate.of(2026, 12, it.toInt()) }.toSet()
        )

        val overview = HabitAnalyticsCalculator.calculateOverview(
            habits = listOf(flexible, daily, archived),
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = today,
            today = today
        )

        assertEquals(2, overview.activeHabitCount)
        assertEquals(1, overview.archivedHabitCount)
        // Total active expected = 3 + 7 = 10; capped active = 3 + 0 = 3 -> 30% (NOT 60%!).
        assertEquals(10, overview.totalPeriodExpected)
        assertEquals(6, overview.totalPeriodCompletions)
        assertEquals(30, overview.periodCompletionPercent)
        assertEquals(30, overview.overallConsistencyPercent)
        assertEquals(1, overview.archivedHabits.size)
        assertEquals(5, overview.archivedHabits.first().totalValidCompletions)
        assertEquals(5, overview.archivedHabits.first().longestStreak)
    }

    @Test
    fun handlesLeapYearYearBoundaryAndTimezoneDateConversion() {
        // Leap year February 2024 has 29 days; non-leap 2026 has 28 days.
        val (_, leapFebEnd) = HabitAnalyticsCalculator.periodBounds(
            AnalyticsPeriodType.MONTH, LocalDate.of(2024, 2, 10)
        )
        assertEquals(LocalDate.of(2024, 2, 29), leapFebEnd)

        val (_, normalFebEnd) = HabitAnalyticsCalculator.periodBounds(
            AnalyticsPeriodType.MONTH, LocalDate.of(2026, 2, 10)
        )
        assertEquals(LocalDate.of(2026, 2, 28), normalFebEnd)

        // ISO week crossing year boundary: Tue Dec 29, 2026 -> Mon Dec 28, 2026 to Sun Jan 3, 2027.
        val (crossStart, crossEnd) = HabitAnalyticsCalculator.periodBounds(
            AnalyticsPeriodType.WEEK, LocalDate.of(2026, 12, 29)
        )
        assertEquals(LocalDate.of(2026, 12, 28), crossStart)
        assertEquals(LocalDate.of(2027, 1, 3), crossEnd)

        // Same UTC instant falls on different calendar dates in New York vs Kolkata.
        val instant = Instant.parse("2026-12-29T20:00:00Z")
        assertEquals(
            LocalDate.of(2026, 12, 29),
            HabitAnalyticsCalculator.localDateForInstant(instant, ZoneId.of("America/New_York"))
        )
        assertEquals(
            LocalDate.of(2026, 12, 30),
            HabitAnalyticsCalculator.localDateForInstant(instant, ZoneId.of("Asia/Kolkata"))
        )
    }
}
