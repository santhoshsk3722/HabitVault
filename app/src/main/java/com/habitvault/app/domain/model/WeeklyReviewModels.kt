package com.habitvault.app.domain.model

import java.time.LocalDate

enum class EvidenceConfidence(val label: String) {
    LOW("Low evidence"),
    MEDIUM("Moderate evidence"),
    HIGH("Strong evidence")
}

enum class ImprovementActionType {
    MAINTAIN_STREAK,
    FOCUS_HABIT,
    ADJUST_NUMERIC_TARGET,
    ADJUST_DURATION_TARGET,
    REVIEW_ROUTINE_WORKLOAD
}

data class WeeklyHabitSummary(
    val habitId: Long,
    val habitName: String,
    val trackingType: HabitTrackingType,
    val frequencyType: HabitFrequencyType,
    val completedCount: Int,
    val expectedCount: Int,
    val missedCount: Int,
    val completionPercent: Int?,
    val previousCompletionPercent: Int?,
    val deltaPercentagePoints: Int?,
    val currentStreak: Int,
    val longestStreak: Int,
    val averageGoalPercent: Int? = null,
    val loggedDaysCount: Int = 0
)

data class WeeklyRoutineSummary(
    val routineId: Long,
    val routineName: String,
    val completedCount: Int,
    val expectedCount: Int,
    val completionPercent: Int?,
    val previousCompletionPercent: Int?,
    val deltaPercentagePoints: Int?
)

data class MeasurableGoalAggregate(
    val habitCount: Int,
    val loggedDaysTotal: Int,
    val averageAttainmentPercent: Int?,
    val previousAverageAttainmentPercent: Int?,
    val deltaPercentagePoints: Int?
)

data class WeeklyDelta(
    val previousCompletionPercent: Int?,
    val currentCompletionPercent: Int?,
    /** Exact percentage-point difference (e.g. 75 - 62 = +13 pp), NOT relative percent change. */
    val completionPercentagePointDelta: Int?,
    val previousCompletedCount: Int,
    val currentCompletedCount: Int,
    val completedCountDelta: Int,
    val numericAttainmentPointDelta: Int?,
    val durationAttainmentPointDelta: Int?,
    val routineAveragePointDelta: Int?
)

data class ImprovementRecommendation(
    val id: String,
    val title: String,
    val explanation: String,
    val supportingStats: String,
    val suggestedAction: String,
    val estimatedBenefit: String,
    val confidence: EvidenceConfidence,
    val actionType: ImprovementActionType,
    val relatedHabitId: Long? = null,
    val relatedRoutineId: Long? = null,
    val suggestedTargetValueScaled: Long? = null
)

data class WeeklyInsightStatement(
    val id: String,
    val title: String,
    val detail: String,
    val metricLabel: String? = null
)

data class WeeklyReviewReport(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val today: LocalDate,
    val isCurrentWeek: Boolean,
    val hasSufficientData: Boolean,
    val includesDemoData: Boolean,
    val activeHabitCount: Int,
    val totalCompleted: Int,
    val totalExpected: Int,
    val totalMissed: Int,
    val completionPercent: Int?,
    val bestPerformingHabit: WeeklyHabitSummary?,
    val needsAttentionHabit: WeeklyHabitSummary?,
    val longestActiveStreakHabitName: String?,
    val longestActiveStreakValue: Int,
    val numericGoals: MeasurableGoalAggregate,
    val durationGoals: MeasurableGoalAggregate,
    val habitSummaries: List<WeeklyHabitSummary>,
    val routineSummaries: List<WeeklyRoutineSummary>,
    val delta: WeeklyDelta,
    val insights: List<WeeklyInsightStatement>,
    val recommendations: List<ImprovementRecommendation>
) {
    fun toAggregatedPromptSummary(): String = buildString {
        appendLine("Verified HabitVault Weekly Review ($weekStart to $weekEnd):")
        appendLine("- Active habits evaluated: $activeHabitCount")
        val pct = completionPercent?.let { "$it%" } ?: "N/A"
        appendLine("- Scheduled completions: $totalCompleted / $totalExpected ($pct), missed: $totalMissed")
        delta.completionPercentagePointDelta?.let { pp ->
            val sign = if (pp > 0) "+" else ""
            appendLine("- Week-over-week change: $sign$pp percentage points")
        }
        numericGoals.averageAttainmentPercent?.let {
            appendLine("- Numeric goals avg attainment: $it% (${numericGoals.habitCount} habit(s))")
        }
        durationGoals.averageAttainmentPercent?.let {
            appendLine("- Duration goals avg attainment: $it% (${durationGoals.habitCount} habit(s))")
        }
        if (routineSummaries.isNotEmpty()) {
            val avg = routineSummaries.mapNotNull { it.completionPercent }.takeIf { it.isNotEmpty() }?.average()?.toInt()
            if (avg != null) appendLine("- Routine avg completion: $avg% across ${routineSummaries.size} routine(s)")
        }
        if (longestActiveStreakValue > 0) {
            appendLine("- Best active streak value: $longestActiveStreakValue")
        }
    }

    fun toDetailedPromptSummary(): String = buildString {
        append(toAggregatedPromptSummary())
        bestPerformingHabit?.let {
            appendLine("- Best habit: '${it.habitName}' (${it.completedCount}/${it.expectedCount}, ${it.completionPercent ?: 0}%)")
        }
        needsAttentionHabit?.let {
            appendLine("- Weakest habit: '${it.habitName}' (${it.completedCount}/${it.expectedCount}, ${it.completionPercent ?: 0}%)")
        }
        routineSummaries.take(6).forEach { r ->
            appendLine("- Routine '${r.routineName}': ${r.completedCount}/${r.expectedCount} (${r.completionPercent ?: 0}%)")
        }
        recommendations.take(4).forEach { rec ->
            appendLine("- Local recommendation: ${rec.title} (${rec.supportingStats})")
        }
    }
}
