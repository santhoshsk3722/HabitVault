package com.habitvault.app.domain.ai

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import java.time.LocalDate

class GenerateHabitSuggestionsUseCase(
    private val aiRepository: AiRepository
) {
    suspend operator fun invoke(
        prompt: String,
        preferences: AiPreferences = aiRepository.getPreferences()
    ): AiResult<List<AiHabitSuggestion>> {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Describe the habits you want to build first."))
        }
        return aiRepository.generateHabitSuggestions(cleaned, preferences)
    }
}

class GenerateRoutineSuggestionsUseCase(
    private val aiRepository: AiRepository
) {
    suspend operator fun invoke(
        prompt: String,
        preferences: AiPreferences = aiRepository.getPreferences()
    ): AiResult<AiRoutineSuggestion> {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Describe the routine you want to create first."))
        }
        return aiRepository.generateRoutineSuggestion(cleaned, preferences)
    }
}

class GenerateWeeklyInsightsUseCase(
    private val aiRepository: AiRepository
) {
    fun buildLocalReport(
        today: LocalDate,
        habits: List<Habit>,
        routines: List<HabitRoutine>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>,
        progressEntriesByHabit: Map<Long, List<HabitProgressEntry>>
    ): LocalInsightReport = LocalInsightEngine.analyze(
        today = today,
        habits = habits,
        routines = routines,
        completedDatesByHabit = completedDatesByHabit,
        progressEntriesByHabit = progressEntriesByHabit
    )

    suspend fun generateCloudSummary(
        report: LocalInsightReport,
        preferences: AiPreferences = aiRepository.getPreferences()
    ): AiResult<AiWeeklySummary> = aiRepository.generateWeeklySummary(report, preferences)
}

class GenerateProductivityAdviceUseCase(
    private val aiRepository: AiRepository
) {
    suspend operator fun invoke(
        question: String,
        report: LocalInsightReport,
        preferences: AiPreferences = aiRepository.getPreferences()
    ): AiResult<AiCoachAnswer> {
        val cleaned = question.trim()
        if (cleaned.isEmpty()) {
            return AiResult.Failure(AiError(AiErrorKind.MALFORMED_RESPONSE, "Enter a question for the productivity coach."))
        }
        return aiRepository.askCoach(cleaned, report, preferences)
    }
}
