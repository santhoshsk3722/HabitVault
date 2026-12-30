package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.EvidenceConfidence
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.model.ImprovementActionType
import com.habitvault.app.domain.model.ImprovementRecommendation
import com.habitvault.app.domain.model.MeasurableGoalAggregate
import com.habitvault.app.domain.model.WeeklyDelta
import com.habitvault.app.domain.model.WeeklyHabitSummary
import com.habitvault.app.domain.model.WeeklyInsightStatement
import com.habitvault.app.domain.model.WeeklyReviewReport
import com.habitvault.app.domain.model.WeeklyRoutineSummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Deterministic Smart Weekly Review calculator.
 *
 * Design guarantees:
 * - Reuses [HabitAnalyticsCalculator] and [HabitStreakCalculator] as the single source of truth.
 * - Uses percentage-point deltas (`current - previous`), never misleading relative percentages.
 * - Excludes future dates, respects habit start dates, scheduled weekdays, and CUSTOM_WEEKLY rules.
 * - Excludes archived habits from active weekly statistics.
 * - Excludes temporary demo records (`isDemo = true`) by default so genuine summaries stay uncontaminated.
 * - Avoids noisy target/focus recommendations based on a single isolated missed day.
 */
object WeeklyReviewCalculator {

    private const val MIN_EXPECTED_FOR_DATA_SUFFICIENCY = 3
    private const val MAX_RECOMMENDATIONS = 5

    fun calculate(
        anchorDate: LocalDate,
        today: LocalDate,
        habits: List<Habit>,
        routines: List<HabitRoutine>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        progressEntriesByHabit: Map<Long, List<HabitProgressEntry>>,
        excludeDemo: Boolean = true,
        dismissedRecommendationIds: Set<String> = emptySet()
    ): WeeklyReviewReport {
        val safeAnchor = if (anchorDate.isAfter(today)) today else anchorDate
        val (weekStart, weekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, safeAnchor)
        val prevWeekStart = weekStart.minusWeeks(1)
        val prevWeekEnd = weekEnd.minusWeeks(1)
        val (_, currentWeekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, today)
        val isCurrentWeek = weekEnd == currentWeekEnd

        val filteredHabits = habits.filter { !it.isArchived && (!excludeDemo || !it.isDemo) }
        val filteredRoutines = routines.filter { !excludeDemo || !it.isDemo }

        var totalCompleted = 0
        var totalExpected = 0
        var prevTotalCompleted = 0
        var prevTotalExpected = 0
        var bestStreakValue = 0
        var bestStreakHabitName: String? = null

        val habitSummaries = mutableListOf<WeeklyHabitSummary>()
        val recommendations = mutableListOf<ImprovementRecommendation>()
        val insights = mutableListOf<WeeklyInsightStatement>()

        for (habit in filteredHabits) {
            val validDates = completedDatesByHabit[habit.id].orEmpty().filterTo(mutableSetOf()) { date ->
                !date.isBefore(habit.startDate) && !date.isAfter(today)
            }
            val currentMetrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                habit = habit,
                completedDates = validDates,
                periodStart = weekStart,
                periodEnd = weekEnd,
                today = today
            )
            val prevMetrics = HabitAnalyticsCalculator.calculatePeriodMetrics(
                habit = habit,
                completedDates = validDates,
                periodStart = prevWeekStart,
                periodEnd = prevWeekEnd,
                today = today
            )

            totalCompleted += currentMetrics.cappedCompletedCount
            totalExpected += currentMetrics.expectedCount
            prevTotalCompleted += prevMetrics.cappedCompletedCount
            prevTotalExpected += prevMetrics.expectedCount

            val currentStreak = HabitStreakCalculator.calculateCurrentStreak(habit, validDates, today)
            val longestStreak = HabitStreakCalculator.calculateLongestStreak(habit, validDates, today)
            if (currentStreak > bestStreakValue) {
                bestStreakValue = currentStreak
                bestStreakHabitName = habit.name
            }

            val currentGoalAvg = computeGoalAttainment(
                habit = habit,
                entries = progressEntriesByHabit[habit.id].orEmpty(),
                windowStart = weekStart,
                windowEnd = minOf(weekEnd, today)
            )
            val deltaPp = if (currentMetrics.completionPercent != null && prevMetrics.completionPercent != null) {
                currentMetrics.completionPercent - prevMetrics.completionPercent
            } else {
                null
            }
            val missedCount = (currentMetrics.expectedCount - currentMetrics.cappedCompletedCount).coerceAtLeast(0)

            val summary = WeeklyHabitSummary(
                habitId = habit.id,
                habitName = habit.name,
                trackingType = habit.trackingType,
                frequencyType = habit.frequency.type,
                completedCount = currentMetrics.cappedCompletedCount,
                expectedCount = currentMetrics.expectedCount,
                missedCount = missedCount,
                completionPercent = currentMetrics.completionPercent,
                previousCompletionPercent = prevMetrics.completionPercent,
                deltaPercentagePoints = deltaPp,
                currentStreak = currentStreak,
                longestStreak = longestStreak,
                averageGoalPercent = currentGoalAvg.first,
                loggedDaysCount = currentGoalAvg.second
            )
            habitSummaries.add(summary)

            // Guard against noisy recommendations from a single isolated miss or insufficient history.
            if (missedCount >= 2 && currentMetrics.expectedCount >= 3) {
                val confidence = when {
                    currentMetrics.expectedCount >= 5 && prevMetrics.expectedCount >= 3 -> EvidenceConfidence.HIGH
                    currentMetrics.expectedCount >= 3 -> EvidenceConfidence.MEDIUM
                    else -> EvidenceConfidence.LOW
                }
                if (habit.trackingType.isMeasurable && currentGoalAvg.first != null && currentGoalAvg.first in 35..82 && currentGoalAvg.second >= 2) {
                    val currentTarget = habit.targetValueScaled ?: 0L
                    val suggestedTarget = computeGentleTargetReduction(habit.trackingType, currentTarget)
                    val formattedSuggested = HabitProgressFormat.formatScaledValue(
                        habit.trackingType,
                        suggestedTarget,
                        habit.targetUnit
                    )
                    recommendations.add(
                        ImprovementRecommendation(
                            id = "adjust_target_${habit.id}_${weekStart}",
                            title = "Try a lighter target for ${habit.name}",
                            explanation = "Logged entries averaged ${currentGoalAvg.first}% of your target across ${currentGoalAvg.second} day(s) this week.",
                            supportingStats = "Avg ${currentGoalAvg.first}% attainment (${currentMetrics.cappedCompletedCount}/${currentMetrics.expectedCount} days completed)",
                            suggestedAction = "Temporarily adjust daily target to $formattedSuggested to rebuild momentum.",
                            estimatedBenefit = "Estimate: may make daily completion more achievable until consistency reaches 80%+.",
                            confidence = confidence,
                            actionType = if (habit.trackingType == HabitTrackingType.DURATION) {
                                ImprovementActionType.ADJUST_DURATION_TARGET
                            } else {
                                ImprovementActionType.ADJUST_NUMERIC_TARGET
                            },
                            relatedHabitId = habit.id,
                            suggestedTargetValueScaled = suggestedTarget
                        )
                    )
                } else {
                    recommendations.add(
                        ImprovementRecommendation(
                            id = "focus_habit_${habit.id}_${weekStart}",
                            title = "Prioritize ${habit.name} next week",
                            explanation = "Missed $missedCount of ${currentMetrics.expectedCount} scheduled opportunities this week.",
                            supportingStats = "${currentMetrics.cappedCompletedCount}/${currentMetrics.expectedCount} completed (${currentMetrics.completionPercent ?: 0}%)",
                            suggestedAction = "Pick a fixed cue or move it earlier in your day before other tasks compete.",
                            estimatedBenefit = "Estimate: focusing on 1–2 missed habits typically lifts weekly consistency faster than changing everything.",
                            confidence = confidence,
                            actionType = ImprovementActionType.FOCUS_HABIT,
                            relatedHabitId = habit.id
                        )
                    )
                }
            }
        }

        // Routine-level comparisons
        val routineSummaries = filteredRoutines.mapNotNull { routine ->
            val assigned = filteredHabits.filter { it.routineId == routine.id }
            if (assigned.isEmpty()) return@mapNotNull null
            var curComp = 0
            var curExp = 0
            var prevComp = 0
            var prevExp = 0
            for (habit in assigned) {
                val validDates = completedDatesByHabit[habit.id].orEmpty().filterTo(mutableSetOf()) { d ->
                    !d.isBefore(habit.startDate) && !d.isAfter(today)
                }
                val c = HabitAnalyticsCalculator.calculatePeriodMetrics(habit, validDates, weekStart, weekEnd, today)
                val p = HabitAnalyticsCalculator.calculatePeriodMetrics(habit, validDates, prevWeekStart, prevWeekEnd, today)
                curComp += c.cappedCompletedCount
                curExp += c.expectedCount
                prevComp += p.cappedCompletedCount
                prevExp += p.expectedCount
            }
            if (curExp == 0 && prevExp == 0) return@mapNotNull null
            val curPct = if (curExp == 0) null else ((curComp * 100f) / curExp).roundToInt().coerceIn(0, 100)
            val prevPct = if (prevExp == 0) null else ((prevComp * 100f) / prevExp).roundToInt().coerceIn(0, 100)
            val delta = if (curPct != null && prevPct != null) curPct - prevPct else null
            WeeklyRoutineSummary(
                routineId = routine.id,
                routineName = routine.name,
                completedCount = curComp,
                expectedCount = curExp,
                completionPercent = curPct,
                previousCompletionPercent = prevPct,
                deltaPercentagePoints = delta
            )
        }.sortedByDescending { it.completionPercent ?: -1 }

        // Recommend reviewing an overloaded/underperforming routine when strong evidence exists.
        routineSummaries.lastOrNull { (it.expectedCount >= 6) && ((it.completionPercent ?: 100) < 55) }?.let { weak ->
            recommendations.add(
                ImprovementRecommendation(
                    id = "routine_load_${weak.routineId}_${weekStart}",
                    title = "Lighten ${weak.routineName}",
                    explanation = "${weak.routineName} reached ${weak.completionPercent}% across ${weak.expectedCount} scheduled items this week.",
                    supportingStats = "${weak.completedCount}/${weak.expectedCount} completed",
                    suggestedAction = "Move one lower-priority habit out of ${weak.routineName} or trim the time window.",
                    estimatedBenefit = "Estimate: reducing routine workload can improve completion on core habits.",
                    confidence = EvidenceConfidence.MEDIUM,
                    actionType = ImprovementActionType.REVIEW_ROUTINE_WORKLOAD,
                    relatedRoutineId = weak.routineId
                )
            )
        }

        // Measurable aggregates
        val numericAggregate = aggregateGoals(
            habits = filteredHabits.filter { it.trackingType == HabitTrackingType.NUMERIC },
            entriesByHabit = progressEntriesByHabit,
            weekStart = weekStart,
            weekEnd = minOf(weekEnd, today),
            prevStart = prevWeekStart,
            prevEnd = prevWeekEnd
        )
        val durationAggregate = aggregateGoals(
            habits = filteredHabits.filter { it.trackingType == HabitTrackingType.DURATION },
            entriesByHabit = progressEntriesByHabit,
            weekStart = weekStart,
            weekEnd = minOf(weekEnd, today),
            prevStart = prevWeekStart,
            prevEnd = prevWeekEnd
        )

        val currentPercent = if (totalExpected == 0) null else ((totalCompleted * 100f) / totalExpected).roundToInt().coerceIn(0, 100)
        val prevPercent = if (prevTotalExpected == 0) null else ((prevTotalCompleted * 100f) / prevTotalExpected).roundToInt().coerceIn(0, 100)
        val completionPpDelta = if (currentPercent != null && prevPercent != null) currentPercent - prevPercent else null

        val curRoutineAvg = routineSummaries.mapNotNull { it.completionPercent }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val prevRoutineAvg = routineSummaries.mapNotNull { it.previousCompletionPercent }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val routineDelta = if (curRoutineAvg != null && prevRoutineAvg != null) curRoutineAvg - prevRoutineAvg else null

        val bestHabit = habitSummaries
            .filter { it.expectedCount > 0 }
            .maxWithOrNull(compareBy<WeeklyHabitSummary> { it.completionPercent ?: -1 }.thenBy { it.completedCount })
        val needsAttentionHabit = habitSummaries
            .filter { it.expectedCount >= 2 && it.missedCount > 0 }
            .minWithOrNull(compareBy<WeeklyHabitSummary> { it.completionPercent ?: 101 }.thenByDescending { it.missedCount })

        // Positive streak maintenance recommendation
        if (bestHabit != null && bestHabit.currentStreak >= 5 && (bestHabit.completionPercent ?: 0) >= 85) {
            recommendations.add(
                ImprovementRecommendation(
                    id = "maintain_${bestHabit.habitId}_${weekStart}",
                    title = "Protect your ${bestHabit.habitName} streak",
                    explanation = "You completed ${bestHabit.completedCount}/${bestHabit.expectedCount} scheduled opportunities this week.",
                    supportingStats = "${bestHabit.currentStreak} active streak • ${bestHabit.completionPercent}% this week",
                    suggestedAction = "Keep this habit's existing cue and target steady next week.",
                    estimatedBenefit = "Estimate: keeping winning habits stable avoids burnout while working on weaker areas.",
                    confidence = EvidenceConfidence.HIGH,
                    actionType = ImprovementActionType.MAINTAIN_STREAK,
                    relatedHabitId = bestHabit.habitId
                )
            )
        }

        // Traceable factual insights (zero unsupported claims!)
        if (bestHabit != null && (bestHabit.completionPercent ?: 0) >= 75) {
            insights.add(
                WeeklyInsightStatement(
                    id = "best_habit",
                    title = "Most consistent habit: ${bestHabit.habitName}",
                    detail = "${bestHabit.completedCount} of ${bestHabit.expectedCount} scheduled opportunities completed this week.",
                    metricLabel = "${bestHabit.completionPercent}%"
                )
            )
        }
        habitSummaries.maxByOrNull { it.deltaPercentagePoints ?: Int.MIN_VALUE }
            ?.takeIf { (it.deltaPercentagePoints ?: 0) >= 15 }
            ?.let { improved ->
                insights.add(
                    WeeklyInsightStatement(
                        id = "improved_${improved.habitId}",
                        title = "Improving consistency: ${improved.habitName}",
                        detail = "Up +${improved.deltaPercentagePoints} percentage points compared with the previous week.",
                        metricLabel = "+${improved.deltaPercentagePoints} pp"
                    )
                )
            }
        habitSummaries.minByOrNull { it.deltaPercentagePoints ?: Int.MAX_VALUE }
            ?.takeIf { (it.deltaPercentagePoints ?: 0) <= -15 }
            ?.let { declined ->
                insights.add(
                    WeeklyInsightStatement(
                        id = "declined_${declined.habitId}",
                        title = "Declining completion: ${declined.habitName}",
                        detail = "Down ${declined.deltaPercentagePoints} percentage points compared with the previous week.",
                        metricLabel = "${declined.deltaPercentagePoints} pp"
                    )
                )
            }
        routineSummaries.firstOrNull()?.takeIf { (it.completionPercent ?: 0) > 0 }?.let { topRoutine ->
            insights.add(
                WeeklyInsightStatement(
                    id = "top_routine",
                    title = "Most productive routine: ${topRoutine.routineName}",
                    detail = "${topRoutine.completedCount} of ${topRoutine.expectedCount} scheduled items completed.",
                    metricLabel = "${topRoutine.completionPercent}%"
                )
            )
        }
        if (numericAggregate.averageAttainmentPercent != null) {
            insights.add(
                WeeklyInsightStatement(
                    id = "numeric_goals",
                    title = "Numeric goal attainment",
                    detail = "Logged numeric habits averaged ${numericAggregate.averageAttainmentPercent}% of target across ${numericAggregate.loggedDaysTotal} logged day(s).",
                    metricLabel = "${numericAggregate.averageAttainmentPercent}%"
                )
            )
        }
        if (durationAggregate.averageAttainmentPercent != null) {
            insights.add(
                WeeklyInsightStatement(
                    id = "duration_goals",
                    title = "Duration goal attainment",
                    detail = "Logged duration habits averaged ${durationAggregate.averageAttainmentPercent}% of target across ${durationAggregate.loggedDaysTotal} logged day(s).",
                    metricLabel = "${durationAggregate.averageAttainmentPercent}%"
                )
            )
        }
        if (bestStreakHabitName != null && bestStreakValue >= 3) {
            val unit = filteredHabits.firstOrNull { it.name == bestStreakHabitName }?.frequency?.type
            val suffix = if (unit == HabitFrequencyType.CUSTOM_WEEKLY) "wk" else "d"
            insights.add(
                WeeklyInsightStatement(
                    id = "longest_active_streak",
                    title = "Longest active streak: $bestStreakHabitName",
                    detail = "Currently at $bestStreakValue$suffix in a row based on recorded logs.",
                    metricLabel = "$bestStreakValue$suffix"
                )
            )
        }

        val visibleRecommendations = recommendations
            .distinctBy { it.id }
            .filterNot { it.id in dismissedRecommendationIds }
            .sortedByDescending { it.confidence.ordinal }
            .take(MAX_RECOMMENDATIONS)

        return WeeklyReviewReport(
            weekStart = weekStart,
            weekEnd = weekEnd,
            today = today,
            isCurrentWeek = isCurrentWeek,
            hasSufficientData = totalExpected >= MIN_EXPECTED_FOR_DATA_SUFFICIENCY,
            includesDemoData = !excludeDemo,
            activeHabitCount = filteredHabits.size,
            totalCompleted = totalCompleted,
            totalExpected = totalExpected,
            totalMissed = (totalExpected - totalCompleted).coerceAtLeast(0),
            completionPercent = currentPercent,
            bestPerformingHabit = bestHabit,
            needsAttentionHabit = needsAttentionHabit,
            longestActiveStreakHabitName = bestStreakHabitName,
            longestActiveStreakValue = bestStreakValue,
            numericGoals = numericAggregate,
            durationGoals = durationAggregate,
            habitSummaries = habitSummaries.sortedBy { it.completionPercent ?: 101 },
            routineSummaries = routineSummaries,
            delta = WeeklyDelta(
                previousCompletionPercent = prevPercent,
                currentCompletionPercent = currentPercent,
                completionPercentagePointDelta = completionPpDelta,
                previousCompletedCount = prevTotalCompleted,
                currentCompletedCount = totalCompleted,
                completedCountDelta = totalCompleted - prevTotalCompleted,
                numericAttainmentPointDelta = numericAggregate.deltaPercentagePoints,
                durationAttainmentPointDelta = durationAggregate.deltaPercentagePoints,
                routineAveragePointDelta = routineDelta
            ),
            insights = insights,
            recommendations = visibleRecommendations
        )
    }

    private fun aggregateGoals(
        habits: List<Habit>,
        entriesByHabit: Map<Long, List<HabitProgressEntry>>,
        weekStart: LocalDate,
        weekEnd: LocalDate,
        prevStart: LocalDate,
        prevEnd: LocalDate
    ): MeasurableGoalAggregate {
        val currentPercents = mutableListOf<Int>()
        val prevPercents = mutableListOf<Int>()
        var loggedDaysTotal = 0

        for (habit in habits) {
            val (curAvg, curDays) = computeGoalAttainment(habit, entriesByHabit[habit.id].orEmpty(), weekStart, weekEnd)
            val (prevAvg, _) = computeGoalAttainment(habit, entriesByHabit[habit.id].orEmpty(), prevStart, prevEnd)
            if (curAvg != null) currentPercents.add(curAvg)
            if (prevAvg != null) prevPercents.add(prevAvg)
            loggedDaysTotal += curDays
        }

        val curOverall = currentPercents.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val prevOverall = prevPercents.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val delta = if (curOverall != null && prevOverall != null) curOverall - prevOverall else null

        return MeasurableGoalAggregate(
            habitCount = habits.size,
            loggedDaysTotal = loggedDaysTotal,
            averageAttainmentPercent = curOverall,
            previousAverageAttainmentPercent = prevOverall,
            deltaPercentagePoints = delta
        )
    }

    private fun computeGoalAttainment(
        habit: Habit,
        entries: List<HabitProgressEntry>,
        windowStart: LocalDate,
        windowEnd: LocalDate
    ): Pair<Int?, Int> {
        if (!habit.trackingType.isMeasurable || windowStart.isAfter(windowEnd)) return null to 0
        val target = habit.targetValueScaled ?: return null to 0
        if (target <= 0L) return null to 0

        val validEntries = entries.filter {
            !it.date.isBefore(habit.startDate) &&
                !it.date.isBefore(windowStart) &&
                !it.date.isAfter(windowEnd) &&
                it.valueScaled > 0L
        }
        val byDay = validEntries.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.valueScaled } }
        if (byDay.isEmpty()) return null to 0
        val avg = byDay.values.map { total ->
            BigDecimal.valueOf(total)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(target), 0, RoundingMode.HALF_UP)
                .toInt()
                .coerceIn(0, 200)
        }.average().roundToInt()
        return avg to byDay.size
    }

    private fun computeGentleTargetReduction(trackingType: HabitTrackingType, currentTargetScaled: Long): Long {
        val reduced = (currentTargetScaled * 0.8).roundToInt().toLong().coerceAtLeast(1L)
        return if (trackingType == HabitTrackingType.DURATION) {
            // Round gently to nearest minute (minimum 5 min if originally >= 5 min).
            val mins = (reduced / 60L).coerceAtLeast(if (currentTargetScaled >= 300L) 5L else 1L)
            mins * 60L
        } else {
            // Keep clean scaled milli-units (round to nearest whole unit if target >= 5 units).
            if (currentTargetScaled >= 5_000L) {
                ((reduced + 500L) / 1_000L).coerceAtLeast(1L) * 1_000L
            } else {
                reduced
            }
        }
    }
}
