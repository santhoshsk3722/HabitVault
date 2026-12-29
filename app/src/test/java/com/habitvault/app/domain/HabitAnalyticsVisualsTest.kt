package com.habitvault.app.domain

import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.HabitAnalyticsVisualsCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class HabitAnalyticsVisualsTest {

    private fun habit(
        id: Long,
        name: String,
        categoryId: Long = 1L,
        categoryName: String = "Health",
        frequency: HabitFrequency = HabitFrequency(),
        startDate: LocalDate = LocalDate.of(2026, 12, 1),
        isArchived: Boolean = false
    ): Habit = Habit(
        id = id,
        name = name,
        description = "",
        categoryId = categoryId,
        categoryName = categoryName,
        icon = HabitIcon.CHECK,
        color = HabitColor.TEAL,
        frequency = frequency,
        reminderTime = null,
        startDate = startDate,
        isArchived = isArchived,
        createdAtEpochMillis = 0L
    )

    @Test
    fun weeklyTrendChartBuildsSevenDailyBarsAndMarksFutureDaysNull() {
        val today = LocalDate.of(2026, 12, 16) // Wednesday of week Dec 14-20
        val (weekStart, weekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, today)
        val h1 = habit(1L, "Walk")
        val h2 = habit(2L, "Read")
        val logs = mapOf(
            1L to setOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 16)),
            2L to setOf(LocalDate.of(2026, 12, 14))
        )

        val points = HabitAnalyticsVisualsCalculator.buildTrendPoints(
            activeHabits = listOf(h1, h2),
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.WEEK,
            periodStart = weekStart,
            periodEnd = weekEnd,
            today = today
        )

        assertEquals(7, points.size)
        // Monday Dec 14: 2/2 = 100%
        assertEquals(100, points[0].completionPercent)
        assertEquals(2, points[0].completedCount)
        assertEquals(2, points[0].expectedCount)
        // Tuesday Dec 15: 1/2 = 50%
        assertEquals(50, points[1].completionPercent)
        // Thursday Dec 17: future -> null (never misleading 0%)
        assertTrue(points[3].isFuture)
        assertNull(points[3].completionPercent)
    }

    @Test
    fun monthlyTrendChartBuildsWeeklySlicesRespectingMonthBoundaries() {
        val today = LocalDate.of(2026, 12, 15)
        val (monthStart, monthEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.MONTH, today)
        val h1 = habit(1L, "Meditate", startDate = LocalDate.of(2026, 12, 1))
        val logs = mapOf(
            1L to setOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2))
        )

        val points = HabitAnalyticsVisualsCalculator.buildTrendPoints(
            activeHabits = listOf(h1),
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.MONTH,
            periodStart = monthStart,
            periodEnd = monthEnd,
            today = today
        )

        // December 2026 spans 5 Mon-Sun week slices.
        assertEquals(5, points.size)
        assertEquals("W1", points.first().label)
        assertEquals(LocalDate.of(2026, 12, 1), points.first().periodStart)
        assertEquals(LocalDate.of(2026, 12, 6), points.first().periodEnd)
        assertEquals(2, points.first().completedCount)
        assertEquals(6, points.first().expectedCount)
        assertEquals(33, points.first().completionPercent)
        // W4 (Dec 21-27) and W5 (Dec 28-31) are future
        assertTrue(points[3].isFuture)
        assertNull(points[3].completionPercent)
    }

    @Test
    fun calendarHeatmapRespectsStartDatesFutureDatesAndFlexibleWeeklyHabits() {
        val today = LocalDate.of(2026, 12, 16) // Wednesday
        val daily = habit(1L, "Walk", startDate = LocalDate.of(2026, 12, 10))
        val mwf = habit(
            2L,
            "Lift",
            startDate = LocalDate.of(2026, 12, 10),
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )
        val flexible = habit(
            3L,
            "Journal",
            startDate = LocalDate.of(2026, 12, 10),
            frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)
        )
        val logs = mapOf(
            1L to setOf(LocalDate.of(2026, 12, 15)), // Tuesday Dec 15
            2L to emptySet(),
            3L to emptySet()
        )

        val cells = HabitAnalyticsVisualsCalculator.buildCalendarMonthCells(
            activeHabits = listOf(daily, mwf, flexible),
            completedDatesByHabit = logs,
            month = YearMonth.of(2026, 12),
            today = today
        )

        assertEquals(0, cells.size % 7)

        // Dec 9 is before all habit start dates.
        val dec9 = cells.first { it.date == LocalDate.of(2026, 12, 9) }
        assertTrue(dec9.isBeforeAllStarts)
        assertEquals(0, dec9.intensityLevel)
        assertNull(dec9.completionPercent)

        // Tuesday Dec 15: Walk done, Lift unscheduled, Journal flexible (NOT missed!).
        val dec15 = cells.first { it.date == LocalDate.of(2026, 12, 15) }
        assertEquals(1, dec15.completedCount)
        assertEquals(1, dec15.expectedCount)
        assertEquals(100, dec15.completionPercent)
        assertEquals(4, dec15.intensityLevel)
        assertTrue(dec15.missedHabits.isEmpty())
        assertEquals(setOf("Lift", "Journal"), dec15.unscheduledHabits.map { it.name }.toSet())

        // Dec 17 is in the future.
        val dec17 = cells.first { it.date == LocalDate.of(2026, 12, 17) }
        assertTrue(dec17.isFuture)
        assertNull(dec17.completionPercent)
    }

    @Test
    fun categoryBreakdownIncludesUncategorizedExcludesArchivedAndCrownsBest() {
        val today = LocalDate.of(2026, 12, 14)
        val weekStart = LocalDate.of(2026, 12, 14)
        val healthHabit = habit(1L, "Run", categoryId = 2L, categoryName = "Health", startDate = weekStart)
        val uncatHabit = habit(2L, "Notes", categoryId = 9L, categoryName = "   ", startDate = weekStart)
        val archivedHealth = habit(3L, "Old", categoryId = 2L, categoryName = "Health", startDate = weekStart, isArchived = true)

        val overview = HabitAnalyticsCalculator.calculateOverview(
            habits = listOf(healthHabit, uncatHabit, archivedHealth),
            completedDatesByHabit = mapOf(
                1L to setOf(today),
                2L to emptySet(),
                3L to setOf(today)
            ),
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = today,
            today = today
        )

        val (categories, bestId) = HabitAnalyticsVisualsCalculator.buildCategoryBreakdown(overview)
        assertEquals(2, categories.size)
        assertEquals(2L, bestId)

        val health = categories.first { it.categoryName == "Health" }
        assertEquals(1, health.habitCount) // archived excluded!
        assertEquals(100, health.completionPercent)
        assertTrue(health.isBestPerforming)

        val uncat = categories.first { it.categoryName == HabitAnalyticsVisualsCalculator.UNCATEGORIZED_LABEL }
        assertEquals(0, uncat.completionPercent)
        assertFalse(uncat.isBestPerforming)
    }

    @Test
    fun intensityLevelMapsCompletionPercentagesAccurately() {
        assertEquals(0, HabitAnalyticsVisualsCalculator.intensityLevelFor(null, 0))
        assertEquals(0, HabitAnalyticsVisualsCalculator.intensityLevelFor(0, 0))
        assertEquals(1, HabitAnalyticsVisualsCalculator.intensityLevelFor(25, 1))
        assertEquals(2, HabitAnalyticsVisualsCalculator.intensityLevelFor(50, 1))
        assertEquals(3, HabitAnalyticsVisualsCalculator.intensityLevelFor(75, 3))
        assertEquals(4, HabitAnalyticsVisualsCalculator.intensityLevelFor(100, 2))
    }

    @Test
    fun buildVisualBundleSetsNextMonthFlagAccurately() {
        val today = LocalDate.of(2026, 12, 29)
        val currentBundle = HabitAnalyticsVisualsCalculator.buildVisualBundle(
            habits = listOf(habit(1L, "Walk")),
            completedDatesByHabit = emptyMap(),
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = today,
            heatmapMonth = YearMonth.of(2026, 12),
            today = today
        )
        assertFalse(currentBundle.canGoNextHeatmapMonth)

        val pastBundle = HabitAnalyticsVisualsCalculator.buildVisualBundle(
            habits = listOf(habit(1L, "Walk")),
            completedDatesByHabit = emptyMap(),
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = today,
            heatmapMonth = YearMonth.of(2026, 11),
            today = today
        )
        assertTrue(pastBundle.canGoNextHeatmapMonth)
        assertNotNull(pastBundle.calendarCells.firstOrNull { it.date == LocalDate.of(2026, 11, 15) })
    }

    @Test
    fun customWeeklyTrendDoesNotInventDailyTargetsForTargets1And3And7() {
        val weekStart = LocalDate.of(2026, 12, 14) // Monday
        val weekEnd = LocalDate.of(2026, 12, 20)   // Sunday

        for (target in listOf(1, 3, 7)) {
            val flexible = habit(
                id = 1L,
                name = "Flexible $target",
                startDate = weekStart,
                frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = target)
            )
            val completed = setOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 18))

            val bundle = HabitAnalyticsVisualsCalculator.buildVisualBundle(
                habits = listOf(flexible),
                completedDatesByHabit = mapOf(1L to completed),
                periodType = AnalyticsPeriodType.WEEK,
                anchorDate = weekEnd,
                heatmapMonth = YearMonth.of(2026, 12),
                today = weekEnd
            )

            // Overview keeps the exact weekly expected target (1, 3, or 7).
            assertEquals(target, bundle.overview.totalPeriodExpected)
            assertEquals(2, bundle.overview.totalPeriodCompletions)

            // Daily bars never invent expected = 1 for flexible weekly habits.
            assertEquals(7, bundle.trendPoints.size)
            assertEquals(0, bundle.trendPoints.sumOf { it.expectedCount })
            assertEquals(0, bundle.trendPoints.sumOf { it.completedCount })
            assertTrue(bundle.trendPoints.all { it.completionPercent == null })
            assertEquals(2, bundle.trendPoints.sumOf { it.flexibleCompletedCount })
            assertEquals(1, bundle.trendPoints[1].flexibleCompletedCount) // Tuesday
            assertEquals(1, bundle.trendPoints[4].flexibleCompletedCount) // Friday
        }
    }

    @Test
    fun customWeeklyPlusDailyKeepsWeeklyTrendTotalsHonest() {
        val weekStart = LocalDate.of(2026, 12, 14)
        val weekEnd = LocalDate.of(2026, 12, 20)
        val daily = habit(id = 1L, name = "Read", startDate = weekStart)
        val weekly = habit(
            id = 2L,
            name = "Gym",
            startDate = weekStart,
            frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)
        )
        val logs = mapOf(
            1L to setOf(LocalDate.of(2026, 12, 14)),
            2L to setOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 16))
        )

        val bundle = HabitAnalyticsVisualsCalculator.buildVisualBundle(
            habits = listOf(daily, weekly),
            completedDatesByHabit = logs,
            periodType = AnalyticsPeriodType.WEEK,
            anchorDate = weekEnd,
            heatmapMonth = YearMonth.of(2026, 12),
            today = weekEnd
        )

        // Overview totals 7 (daily) + 3 (weekly) = 10 expected.
        assertEquals(10, bundle.overview.totalPeriodExpected)
        // Daily bars track only the 7 scheduled daily expectations plus flexible completions separately.
        assertEquals(7, bundle.trendPoints.sumOf { it.expectedCount })
        assertEquals(1, bundle.trendPoints.sumOf { it.completedCount })
        assertEquals(2, bundle.trendPoints.sumOf { it.flexibleCompletedCount })
    }

    @Test
    fun calendarHeatmapOffDayCompletionsDoNotInflateScheduledProgress() {
        val tuesday = LocalDate.of(2026, 12, 15)
        val monday = LocalDate.of(2026, 12, 14)
        val mwf = habit(
            id = 1L,
            name = "Lift",
            startDate = monday,
            frequency = HabitFrequency(
                type = HabitFrequencyType.SELECTED_WEEKDAYS,
                selectedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                weeklyTargetCount = 3
            )
        )
        val daily = habit(id = 2L, name = "Read", startDate = monday)
        val flexible = habit(
            id = 3L,
            name = "Journal",
            startDate = monday,
            frequency = HabitFrequency(type = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 3)
        )

        // (a) Off-day completion (Lift on Tuesday) with scheduled habit (Read) missed.
        val cellsWithMissed = HabitAnalyticsVisualsCalculator.buildCalendarMonthCells(
            activeHabits = listOf(mwf, daily),
            completedDatesByHabit = mapOf(1L to setOf(tuesday), 2L to emptySet()),
            month = YearMonth.of(2026, 12),
            today = tuesday
        )
        val tueMissed = cellsWithMissed.first { it.date == tuesday }
        assertEquals(0, tueMissed.completedCount)
        assertEquals(1, tueMissed.expectedCount)
        assertEquals(0, tueMissed.completionPercent)
        assertEquals(0, tueMissed.intensityLevel)
        assertEquals(listOf("Read"), tueMissed.missedHabits.map { it.name })
        assertEquals(listOf("Lift"), tueMissed.offDayCompletedHabits.map { it.name })

        // (b) Off-day completion when nothing was scheduled -> no fabricated percentage.
        val cellsNothingScheduled = HabitAnalyticsVisualsCalculator.buildCalendarMonthCells(
            activeHabits = listOf(mwf),
            completedDatesByHabit = mapOf(1L to setOf(tuesday)),
            month = YearMonth.of(2026, 12),
            today = tuesday
        )
        val tueOnlyOffDay = cellsNothingScheduled.first { it.date == tuesday }
        assertEquals(0, tueOnlyOffDay.completedCount)
        assertEquals(0, tueOnlyOffDay.expectedCount)
        assertNull(tueOnlyOffDay.completionPercent)
        assertEquals(0, tueOnlyOffDay.intensityLevel)
        assertEquals(listOf("Lift"), tueOnlyOffDay.offDayCompletedHabits.map { it.name })

        // (c) Normal scheduled completion -> 100%, intensity 4, empty off-day list.
        val cellsNormal = HabitAnalyticsVisualsCalculator.buildCalendarMonthCells(
            activeHabits = listOf(daily),
            completedDatesByHabit = mapOf(2L to setOf(tuesday)),
            month = YearMonth.of(2026, 12),
            today = tuesday
        )
        val tueNormal = cellsNormal.first { it.date == tuesday }
        assertEquals(1, tueNormal.completedCount)
        assertEquals(1, tueNormal.expectedCount)
        assertEquals(100, tueNormal.completionPercent)
        assertEquals(4, tueNormal.intensityLevel)
        assertTrue(tueNormal.offDayCompletedHabits.isEmpty())

        // (d) CUSTOM_WEEKLY flexible completion counts when done and is not missed when uncompleted.
        val cellsFlexDone = HabitAnalyticsVisualsCalculator.buildCalendarMonthCells(
            activeHabits = listOf(flexible),
            completedDatesByHabit = mapOf(3L to setOf(tuesday)),
            month = YearMonth.of(2026, 12),
            today = tuesday
        )
        val tueFlexDone = cellsFlexDone.first { it.date == tuesday }
        assertEquals(1, tueFlexDone.completedCount)
        assertEquals(1, tueFlexDone.expectedCount)
        assertEquals(100, tueFlexDone.completionPercent)
        assertEquals(4, tueFlexDone.intensityLevel)
        assertTrue(tueFlexDone.missedHabits.isEmpty())
    }
}
