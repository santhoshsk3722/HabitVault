package com.habitvault.app.presentation.review

import com.habitvault.app.domain.ai.AiConfiguration
import com.habitvault.app.domain.ai.AiImprovementPlan
import com.habitvault.app.domain.ai.AiWeeklyReviewExplanation
import com.habitvault.app.domain.model.ImprovementRecommendation
import com.habitvault.app.domain.model.WeeklyReviewReport

data class WeeklyReviewUiState(
    val isLoading: Boolean = true,
    val canGoNextWeek: Boolean = false,
    val hasDemoHabitsInDb: Boolean = false,
    val showDemoPreview: Boolean = false,
    val report: WeeklyReviewReport? = null,
    val dismissedCount: Int = 0,
    val aiConfiguration: AiConfiguration = AiConfiguration(
        enabled = false,
        endpointUrl = "",
        modelName = "",
        hasApiKey = false
    ),
    val isCloudBusy: Boolean = false,
    val aiExplanation: AiWeeklyReviewExplanation? = null,
    val aiImprovementPlan: AiImprovementPlan? = null,
    val pendingApplyRecommendation: ImprovementRecommendation? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)
