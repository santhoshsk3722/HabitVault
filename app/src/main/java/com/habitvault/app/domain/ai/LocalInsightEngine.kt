package com.habitvault.app.domain.ai

import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Layer 1: Deterministic, 100% offline productivity intelligence engine.
 * Never invents statistics; every statement is computed directly from real Room records.
 */
object LocalInsightEngine {

    fun analyze(
        today: LocalDate,
        habits: List<Habit>,
        routines: List<HabitRoutine>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        progressEntriesByHabit: Map<Long, List<HabitProgressEntry>>,
        excludeDemo: Boolean = false
    ): LocalInsightReport {
        val activeHabits = habits.filter { !it.isArchived && (!excludeDemo || !it.isDemo) }
        val filteredRoutines = routines.filter { !excludeDemo || !it.isDemo }
        val windowStart = today.minusDays(6L)
        val insights = mutableListOf<LocalInsightItem>()

        var weeklyCompleted = 0
        var weeklyExpected = 0
        var bestStreakDays = 0
        var bestStreakHabitName: String? = null
        val missedHabits = mutableListOf<String>()
        val goalAverages = mutableListOf<HabitGoalAverage>()

        for (habit in activeHabits) {
            val validDates = completedDatesByHabit[habit.id].orEmpty().filterTo(mutableSetOf()) { date ->
                !date.isBefore(habit.startDate) && !date.isAfter(today)
            }
            val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                habit = habit,
                completedDates = validDates,
                periodStart = windowStart,
                periodEnd = today,
                today = today
            )
            weeklyCompleted += metrics.cappedCompletedCount
            weeklyExpected += metrics.expectedCount

            val currentStreak = HabitStreakCalculator.calculateCurrentStreak(habit, validDates, today)
            if (currentStreak > bestStreakDays) {
                bestStreakDays = currentStreak
                bestStreakHabitName = habit.name
            }

            if (metrics.expectedCount > 0 && metrics.cappedCompletedCount < metrics.expectedCount) {
                val missedCount = metrics.expectedCount - metrics.cappedCompletedCount
                missedHabits.add(habit.name)
                if (missedCount >= 2 && insights.size < 6) {
                    insights.add(
                        LocalInsightItem(
                            id = "missed_${habit.id}",
                            title = "${habit.name} needs attention",
                            detail = "Completed on ${metrics.cappedCompletedCount} of ${metrics.expectedCount} scheduled days in the last 7 days.",
                            severity = InsightSeverity.ATTENTION,
                            metricLabel = "${metrics.cappedCompletedCount}/${metrics.expectedCount}"
                        )
                    )
                }
            } else if (metrics.expectedCount >= 5 && metrics.cappedCompletedCount == metrics.expectedCount && insights.size < 6) {
                insights.add(
                    LocalInsightItem(
                        id = "perfect_${habit.id}",
                        title = "Strong week for ${habit.name}",
                        detail = "Completed on all ${metrics.expectedCount} scheduled days over the last week.",
                        severity = InsightSeverity.POSITIVE,
                        metricLabel = "100%"
                    )
                )
            }

            // Measurable goal average over days with logged entries inside the last 7 days.
            if (habit.trackingType.isMeasurable && (habit.targetValueScaled ?: 0L) > 0L) {
                val target = habit.targetValueScaled ?: 0L
                val entriesInWindow = progressEntriesByHabit[habit.id].orEmpty().filter {
                    !it.date.isBefore(windowStart) && !it.date.isAfter(today) && it.valueScaled > 0L
                }
                val totalsByDay = entriesInWindow.groupBy { it.date }
                    .mapValues { (_, list) -> list.sumOf { it.valueScaled } }
                if (totalsByDay.isNotEmpty()) {
                    val avgPercent = totalsByDay.values.map { dayTotal ->
                        BigDecimal.valueOf(dayTotal)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(target), 0, RoundingMode.HALF_UP)
                            .toInt()
                            .coerceAtMost(200)
                    }.average().roundToInt()
                    goalAverages.add(
                        HabitGoalAverage(
                            habitId = habit.id,
                            habitName = habit.name,
                            trackingType = habit.trackingType,
                            averagePercentOfTarget = avgPercent,
                            loggedDays = totalsByDay.size
                        )
                    )
                    if (avgPercent in 40..84 && insights.size < 8) {
                        insights.add(
                            LocalInsightItem(
                                id = "target_${habit.id}",
                                title = "Adjust ${habit.name} target?",
                                detail = "You averaged $avgPercent% of your target across ${totalsByDay.size} logged day(s). Consider lowering the goal slightly until completion stabilizes.",
                                severity = InsightSeverity.INFO,
                                metricLabel = "$avgPercent%"
                            )
                        )
                    } else if (avgPercent >= 115 && insights.size < 8) {
                        insights.add(
                            LocalInsightItem(
                                id = "over_${habit.id}",
                                title = "Consistent overachievement: ${habit.name}",
                                detail = "You averaged $avgPercent% of your target across ${totalsByDay.size} logged day(s).",
                                severity = InsightSeverity.POSITIVE,
                                metricLabel = "$avgPercent%"
                            )
                        )
                    }
                }
            }
        }

        val weeklyPercent = if (weeklyExpected == 0) {
            null
        } else {
            ((weeklyCompleted * 100f) / weeklyExpected).roundToInt().coerceIn(0, 100)
        }

        // Routine-level 7-day stats.
        val routineStats = filteredRoutines.mapNotNull { routine ->
            val assigned = activeHabits.filter { it.routineId == routine.id }
            if (assigned.isEmpty()) return@mapNotNull null
            var comp = 0
            var exp = 0
            for (habit in assigned) {
                val validDates = completedDatesByHabit[habit.id].orEmpty().filterTo(mutableSetOf()) { d ->
                    !d.isBefore(habit.startDate) && !d.isAfter(today)
                }
                val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                    habit = habit,
                    completedDates = validDates,
                    periodStart = windowStart,
                    periodEnd = today,
                    today = today
                )
                comp += metrics.cappedCompletedCount
                exp += metrics.expectedCount
            }
            if (exp == 0) return@mapNotNull null
            RoutinePerformanceStat(
                routineId = routine.id,
                routineName = routine.name,
                completedCount = comp,
                scheduledCount = exp,
                completionPercent = ((comp * 100f) / exp).roundToInt().coerceIn(0, 100)
            )
        }.sortedByDescending { it.completionPercent }

        if (routineStats.size >= 2) {
            val strongest = routineStats.first()
            val weakest = routineStats.last()
            if (strongest.completionPercent - weakest.completionPercent >= 15) {
                insights.add(
                    0,
                    LocalInsightItem(
                        id = "routine_gap_${weakest.routineId}",
                        title = "${weakest.routineName} trails ${strongest.routineName}",
                        detail = "${weakest.routineName} is at ${weakest.completionPercent}% (${weakest.completedCount}/${weakest.scheduledCount}) compared with ${strongest.routineName} at ${strongest.completionPercent}%.",
                        severity = InsightSeverity.INFO,
                        metricLabel = "${weakest.completionPercent}%"
                    )
                )
            }
        }

        if (bestStreakHabitName != null && bestStreakDays >= 3) {
            val unit = activeHabits.firstOrNull { it.name == bestStreakHabitName }?.frequency?.type
            val suffix = if (unit == HabitFrequencyType.CUSTOM_WEEKLY) "wk" else "d"
            insights.add(
                0,
                LocalInsightItem(
                    id = "best_streak",
                    title = "Top active streak: $bestStreakHabitName",
                    detail = "Currently at $bestStreakDays$suffix in a row based on your recorded logs.",
                    severity = InsightSeverity.POSITIVE,
                    metricLabel = "$bestStreakDays$suffix"
                )
            )
        }

        if (activeHabits.isEmpty()) {
            insights.add(
                LocalInsightItem(
                    id = "no_data",
                    title = "No habits tracked yet",
                    detail = "Add habits or load temporary Demo Data from Settings to explore local productivity insights.",
                    severity = InsightSeverity.INFO
                )
            )
        }

        return LocalInsightReport(
            generatedForDate = today.toString(),
            activeHabitCount = activeHabits.size,
            weeklyCompletedCount = weeklyCompleted,
            weeklyScheduledCount = weeklyExpected,
            weeklyCompletionPercent = weeklyPercent,
            bestStreakHabitName = bestStreakHabitName,
            bestStreakDays = bestStreakDays,
            missedLast7DaysHabits = missedHabits,
            goalAverages = goalAverages,
            routineStats = routineStats,
            insights = insights
        )
    }
}
