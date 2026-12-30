package com.habitvault.app.domain.ai

import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitTrackingType
import java.time.DayOfWeek
import java.time.LocalTime

enum class AiCoachingStyle(val key: String, val label: String) {
    FRIENDLY("FRIENDLY", "Friendly"),
    DIRECT("DIRECT", "Direct"),
    PROFESSIONAL("PROFESSIONAL", "Professional"),
    MOTIVATIONAL("MOTIVATIONAL", "Motivational");

    companion object {
        fun fromKey(key: String?): AiCoachingStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: FRIENDLY
    }
}

enum class AiFocusArea(val key: String, val label: String) {
    BALANCED("BALANCED", "Balanced"),
    FITNESS("FITNESS", "Fitness"),
    LEARNING("LEARNING", "Learning"),
    PRODUCTIVITY("PRODUCTIVITY", "Productivity"),
    MINDFULNESS("MINDFULNESS", "Mindfulness");

    companion object {
        fun fromKey(key: String?): AiFocusArea =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: BALANCED
    }
}

enum class AiDifficulty(val key: String, val label: String) {
    EASY("EASY", "Easy"),
    MODERATE("MODERATE", "Moderate"),
    CHALLENGING("CHALLENGING", "Challenging");

    companion object {
        fun fromKey(key: String?): AiDifficulty =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MODERATE
    }
}

enum class AiSuggestionFrequency(val key: String, val label: String) {
    ON_REQUEST("ON_REQUEST", "Only when requested"),
    WEEKLY("WEEKLY", "Weekly"),
    DISABLED("DISABLED", "Disabled");

    companion object {
        fun fromKey(key: String?): AiSuggestionFrequency =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ON_REQUEST
    }
}

data class AiPreferences(
    val localInsightsEnabled: Boolean = true,
    val cloudAiEnabled: Boolean = false,
    val allowDetailedHabitSharing: Boolean = false,
    val coachingStyle: AiCoachingStyle = AiCoachingStyle.FRIENDLY,
    val mainFocus: AiFocusArea = AiFocusArea.BALANCED,
    val difficulty: AiDifficulty = AiDifficulty.MODERATE,
    val dailyAvailableMinutes: Int = 60,
    val suggestionFrequency: AiSuggestionFrequency = AiSuggestionFrequency.ON_REQUEST,
    val endpointUrl: String = DEFAULT_ENDPOINT_URL,
    val modelName: String = DEFAULT_MODEL_NAME
) {
    companion object {
        const val DEFAULT_ENDPOINT_URL = "https://api.openai.com/v1/chat/completions"
        const val DEFAULT_MODEL_NAME = "gpt-4o-mini"
    }
}

data class AiConfiguration(
    val enabled: Boolean,
    val endpointUrl: String,
    val modelName: String,
    val hasApiKey: Boolean
) {
    val isReady: Boolean get() = enabled && endpointUrl.isNotBlank() && modelName.isNotBlank() && hasApiKey
}

data class AiRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val expectJson: Boolean = false,
    val maxTokens: Int = 900,
    val timeoutMillis: Int = 25_000
)

data class AiResponse(
    val rawText: String,
    val modelUsed: String,
    val providerHost: String
)

enum class AiErrorKind {
    DISABLED,
    NOT_CONFIGURED,
    INVALID_ENDPOINT,
    REDIRECT_BLOCKED,
    UNAUTHORIZED,
    RATE_LIMITED,
    OFFLINE,
    TIMEOUT,
    MALFORMED_RESPONSE,
    SERVER_ERROR,
    CANCELLED
}

data class AiError(
    val kind: AiErrorKind,
    val message: String
)

sealed interface AiResult<out T> {
    data class Success<T>(val value: T) : AiResult<T>
    data class Failure(val error: AiError) : AiResult<Nothing>
}

enum class InsightSeverity {
    POSITIVE,
    INFO,
    ATTENTION
}

data class LocalInsightItem(
    val id: String,
    val title: String,
    val detail: String,
    val severity: InsightSeverity,
    val metricLabel: String? = null
)

data class HabitGoalAverage(
    val habitId: Long,
    val habitName: String,
    val trackingType: HabitTrackingType,
    val averagePercentOfTarget: Int,
    val loggedDays: Int
)

data class RoutinePerformanceStat(
    val routineId: Long,
    val routineName: String,
    val completedCount: Int,
    val scheduledCount: Int,
    val completionPercent: Int
)

data class LocalInsightReport(
    val generatedForDate: String,
    val activeHabitCount: Int,
    val weeklyCompletedCount: Int,
    val weeklyScheduledCount: Int,
    val weeklyCompletionPercent: Int?,
    val bestStreakHabitName: String?,
    val bestStreakDays: Int,
    val missedLast7DaysHabits: List<String>,
    val goalAverages: List<HabitGoalAverage>,
    val routineStats: List<RoutinePerformanceStat>,
    val insights: List<LocalInsightItem>
) {
    fun toAggregatedPromptSummary(): String = buildString {
        appendLine("Verified HabitVault 7-day aggregated stats (as of $generatedForDate):")
        appendLine("- Active habits: $activeHabitCount")
        val pct = weeklyCompletionPercent?.let { "$it%" } ?: "N/A"
        appendLine("- 7-day scheduled completions: $weeklyCompletedCount / $weeklyScheduledCount ($pct)")
        if (bestStreakHabitName != null && bestStreakDays > 0) {
            appendLine("- Top active streak: $bestStreakDays days")
        }
        appendLine("- Habits with missed days in last 7: ${missedLast7DaysHabits.size}")
        if (goalAverages.isNotEmpty()) {
            val avg = goalAverages.map { it.averagePercentOfTarget }.average().toInt()
            appendLine("- Measurable goal attainment avg across ${goalAverages.size} habit(s): $avg%")
        }
        if (routineStats.isNotEmpty()) {
            val avgRoutine = routineStats.map { it.completionPercent }.average().toInt()
            appendLine("- Average routine completion rate across ${routineStats.size} routine(s): $avgRoutine%")
        }
    }

    fun toDetailedPromptSummary(): String = buildString {
        append(toAggregatedPromptSummary())
        if (missedLast7DaysHabits.isNotEmpty()) {
            appendLine("- Neglected habits: ${missedLast7DaysHabits.take(8).joinToString(", ")}")
        }
        goalAverages.take(8).forEach { goal ->
            appendLine("- Measurable '${goal.habitName}': ${goal.averagePercentOfTarget}% avg (${goal.loggedDays} logged days)")
        }
        routineStats.take(8).forEach { routine ->
            appendLine("- Routine '${routine.routineName}': ${routine.completionPercent}% (${routine.completedCount}/${routine.scheduledCount})")
        }
    }
}

data class AiHabitSuggestion(
    val id: String,
    val name: String,
    val description: String,
    val trackingType: HabitTrackingType,
    val targetValueScaled: Long?,
    val targetUnit: String,
    val frequencyType: HabitFrequencyType,
    val selectedWeekdays: Set<DayOfWeek>,
    val weeklyTargetCount: Int,
    val suggestedRoutineName: String?,
    val suggestedReminderTime: LocalTime?,
    val explanation: String
)

data class AiRoutineActivity(
    val title: String,
    val estimatedMinutes: Int
)

data class AiRoutineSuggestion(
    val name: String,
    val description: String,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val activities: List<AiRoutineActivity>,
    val suggestedHabitNames: List<String>,
    val explanation: String
)

data class AiCoachAnswer(
    val verifiedStatsSummary: String,
    val interpretation: String,
    val recommendations: List<String>,
    val modelUsed: String,
    val providerHost: String,
    val sharedDetailedData: Boolean
)

data class AiWeeklySummary(
    val verifiedStatsSummary: String,
    val highlight: String,
    val improvements: List<String>,
    val modelUsed: String,
    val providerHost: String
)

data class AiWeeklyReviewExplanation(
    val verifiedStatsSummary: String,
    val trendExplanation: String,
    val patterns: List<String>,
    val priorities: List<String>,
    val modelUsed: String,
    val providerHost: String,
    val sharedDetailedData: Boolean
)

data class AiImprovementPlanItem(
    val title: String,
    val dailyAction: String,
    val suggestedAdjustment: String,
    val explanation: String
)

data class AiImprovementPlan(
    val verifiedStatsSummary: String,
    val overview: String,
    val items: List<AiImprovementPlanItem>,
    val workloadNote: String,
    val modelUsed: String,
    val providerHost: String,
    val sharedDetailedData: Boolean
)
