package com.habitvault.app.domain.ai

/**
 * Provider-independent contract for optional cloud AI completions.
 * Compatible with OpenAI-style chat completion APIs or a future self-hosted backend proxy.
 */
interface AiProvider {
    suspend fun complete(
        configuration: AiConfiguration,
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse>

    suspend fun testConnection(
        configuration: AiConfiguration,
        apiKey: String
    ): AiResult<String>
}

interface AiRepository {
    fun getConfiguration(): AiConfiguration
    fun getPreferences(): AiPreferences
    fun savePreferences(preferences: AiPreferences)
    fun resetPreferences()
    fun saveApiKey(rawKey: String)
    fun removeApiKey()
    fun hasApiKey(): Boolean

    suspend fun testConnection(): AiResult<String>
    suspend fun generateHabitSuggestions(userPrompt: String, preferences: AiPreferences): AiResult<List<AiHabitSuggestion>>
    suspend fun generateRoutineSuggestion(userPrompt: String, preferences: AiPreferences): AiResult<AiRoutineSuggestion>
    suspend fun askCoach(
        question: String,
        insightReport: LocalInsightReport,
        preferences: AiPreferences
    ): AiResult<AiCoachAnswer>
    suspend fun generateWeeklySummary(
        insightReport: LocalInsightReport,
        preferences: AiPreferences
    ): AiResult<AiWeeklySummary>
    suspend fun explainWeeklyReview(
        reviewReport: com.habitvault.app.domain.model.WeeklyReviewReport,
        preferences: AiPreferences
    ): AiResult<AiWeeklyReviewExplanation> = AiResult.Failure(
        AiError(AiErrorKind.NOT_CONFIGURED, "Weekly review explanation is not configured.")
    )
    suspend fun generateImprovementPlan(
        reviewReport: com.habitvault.app.domain.model.WeeklyReviewReport,
        preferences: AiPreferences
    ): AiResult<AiImprovementPlan> = AiResult.Failure(
        AiError(AiErrorKind.NOT_CONFIGURED, "Improvement plan generation is not configured.")
    )
}
