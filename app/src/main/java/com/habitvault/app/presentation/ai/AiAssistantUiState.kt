package com.habitvault.app.presentation.ai

import com.habitvault.app.domain.ai.AiCoachAnswer
import com.habitvault.app.domain.ai.AiConfiguration
import com.habitvault.app.domain.ai.AiHabitSuggestion
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiRoutineSuggestion
import com.habitvault.app.domain.ai.AiWeeklySummary
import com.habitvault.app.domain.ai.LocalInsightReport

enum class AiAssistantTab(val label: String) {
    INSIGHTS("Insights"),
    BUILDER("Builder"),
    COACH("Coach"),
    SETUP("Setup")
}

data class AiAssistantUiState(
    val selectedTab: AiAssistantTab = AiAssistantTab.INSIGHTS,
    val isLoadingReport: Boolean = true,
    val localReport: LocalInsightReport? = null,
    val preferences: AiPreferences = AiPreferences(),
    val configuration: AiConfiguration = AiConfiguration(
        enabled = false,
        endpointUrl = AiPreferences.DEFAULT_ENDPOINT_URL,
        modelName = AiPreferences.DEFAULT_MODEL_NAME,
        hasApiKey = false
    ),
    val isCloudBusy: Boolean = false,
    val connectionStatusMessage: String? = null,
    val habitSuggestions: List<AiHabitSuggestion> = emptyList(),
    val routineSuggestion: AiRoutineSuggestion? = null,
    val coachAnswer: AiCoachAnswer? = null,
    val weeklySummary: AiWeeklySummary? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)
