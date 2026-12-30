package com.habitvault.app.presentation.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.data.ai.WeeklyReviewDismissalStore
import com.habitvault.app.domain.ai.AiRepository
import com.habitvault.app.domain.ai.AiResult
import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.WeeklyReviewCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.ImprovementRecommendation
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WeeklyReviewViewModel(
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider,
    private val dismissalStore: WeeklyReviewDismissalStore,
    private val saveHabitUseCase: SaveHabitUseCase,
    private val aiRepository: AiRepository
) : ViewModel() {

    private val anchorDateFlow = MutableStateFlow(currentDateProvider.currentDate.value)
    private val showDemoPreviewFlow = MutableStateFlow(false)
    private val dismissedIdsFlow = MutableStateFlow(dismissalStore.getDismissedIds())

    private val _uiState = MutableStateFlow(
        WeeklyReviewUiState(aiConfiguration = aiRepository.getConfiguration())
    )
    val uiState: StateFlow<WeeklyReviewUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val controls = combine(anchorDateFlow, showDemoPreviewFlow, dismissedIdsFlow) { a, d, ids ->
                Triple(a, d, ids)
            }
            combine(
                currentDateProvider.currentDate,
                controls,
                habitRepository.observeAllHabits(),
                habitRepository.observeRoutines(),
                combine(habitRepository.observeAllCompletionLogs(), habitRepository.observeAllProgressEntries()) { l, e -> l to e }
            ) { today, (anchor, showDemo, dismissed), habits, routines, (logs, entries) ->
                val hasDemo = habits.any { it.isDemo }
                val report = WeeklyReviewCalculator.calculate(
                    anchorDate = anchor,
                    today = today,
                    habits = habits,
                    routines = routines,
                    completedDatesByHabit = logs.groupBy { it.habitId }.mapValues { (_, list) -> list.map { it.date }.toSet() },
                    progressEntriesByHabit = entries.groupBy { it.habitId },
                    excludeDemo = !showDemo,
                    dismissedRecommendationIds = dismissed
                )
                val (_, currentWeekEnd) = HabitAnalyticsCalculator.periodBounds(AnalyticsPeriodType.WEEK, today)
                Triple(report, hasDemo, report.weekEnd.isBefore(currentWeekEnd))
            }.collect { (report, hasDemo, canGoNext) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        report = report,
                        hasDemoHabitsInDb = hasDemo,
                        showDemoPreview = showDemoPreviewFlow.value,
                        canGoNextWeek = canGoNext,
                        dismissedCount = dismissedIdsFlow.value.size,
                        aiConfiguration = aiRepository.getConfiguration()
                    )
                }
            }
        }
    }

    fun selectPreviousWeek() {
        anchorDateFlow.value = anchorDateFlow.value.minusWeeks(1)
        _uiState.update { it.copy(aiExplanation = null, aiImprovementPlan = null) }
    }

    fun selectNextWeek() {
        val today = currentDateProvider.currentDate.value
        val candidate = anchorDateFlow.value.plusWeeks(1)
        anchorDateFlow.value = if (candidate.isAfter(today)) today else candidate
        _uiState.update { it.copy(aiExplanation = null, aiImprovementPlan = null) }
    }

    fun toggleDemoPreview(includeDemo: Boolean) {
        showDemoPreviewFlow.value = includeDemo
        _uiState.update { it.copy(aiExplanation = null, aiImprovementPlan = null) }
    }

    fun dismissRecommendation(id: String) {
        dismissalStore.dismiss(id)
        dismissedIdsFlow.value = dismissalStore.getDismissedIds()
        _uiState.update { it.copy(feedbackMessage = "Recommendation dismissed.") }
    }

    fun resetDismissedRecommendations() {
        dismissalStore.clearAll()
        dismissedIdsFlow.value = emptySet()
        _uiState.update { it.copy(feedbackMessage = "Restored dismissed recommendations.") }
    }

    fun requestApplyRecommendation(rec: ImprovementRecommendation) {
        _uiState.update { it.copy(pendingApplyRecommendation = rec) }
    }

    fun dismissApplyDialog() {
        _uiState.update { it.copy(pendingApplyRecommendation = null) }
    }

    fun confirmApplyTargetAdjustment() {
        val rec = _uiState.value.pendingApplyRecommendation ?: return
        val habitId = rec.relatedHabitId ?: return
        val newTarget = rec.suggestedTargetValueScaled ?: return
        _uiState.update { it.copy(pendingApplyRecommendation = null) }

        viewModelScope.launch {
            val habit = habitRepository.getHabitById(habitId) ?: run {
                _uiState.update { it.copy(errorMessage = "Habit no longer exists.") }
                return@launch
            }
            val draft = HabitDraft(
                name = habit.name,
                description = habit.description,
                categoryId = habit.categoryId,
                icon = habit.icon,
                color = habit.color,
                frequency = habit.frequency,
                reminderTime = habit.reminderTime,
                startDate = habit.startDate,
                routineId = habit.routineId,
                trackingType = habit.trackingType,
                targetValueScaled = newTarget,
                targetUnit = habit.targetUnit,
                targetDescription = habit.targetDescription
            )
            when (val res = saveHabitUseCase(draft, editingHabitId = habit.id)) {
                is SaveHabitResult.Success -> {
                    dismissalStore.dismiss(rec.id)
                    dismissedIdsFlow.value = dismissalStore.getDismissedIds()
                    _uiState.update { it.copy(feedbackMessage = "Updated target for \"${habit.name}\".") }
                }
                is SaveHabitResult.ValidationError -> {
                    _uiState.update { it.copy(errorMessage = res.targetError ?: "Could not apply target change.") }
                }
            }
        }
    }

    fun explainWeekWithAi() {
        val report = _uiState.value.report ?: return
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = aiRepository.explainWeeklyReview(report, aiRepository.getPreferences())) {
                is AiResult.Success -> _uiState.update { it.copy(isCloudBusy = false, aiExplanation = res.value) }
                is AiResult.Failure -> _uiState.update { it.copy(isCloudBusy = false, errorMessage = res.error.message) }
            }
        }
    }

    fun generateAiImprovementPlan() {
        val report = _uiState.value.report ?: return
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = aiRepository.generateImprovementPlan(report, aiRepository.getPreferences())) {
                is AiResult.Success -> _uiState.update { it.copy(isCloudBusy = false, aiImprovementPlan = res.value) }
                is AiResult.Failure -> _uiState.update { it.copy(isCloudBusy = false, errorMessage = res.error.message) }
            }
        }
    }

    fun dismissAiOutputs() {
        _uiState.update { it.copy(aiExplanation = null, aiImprovementPlan = null) }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun consumeError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val habitRepository: HabitRepository,
        private val currentDateProvider: CurrentDateProvider,
        private val dismissalStore: WeeklyReviewDismissalStore,
        private val saveHabitUseCase: SaveHabitUseCase,
        private val aiRepository: AiRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(WeeklyReviewViewModel::class.java)) {
                return WeeklyReviewViewModel(
                    habitRepository = habitRepository,
                    currentDateProvider = currentDateProvider,
                    dismissalStore = dismissalStore,
                    saveHabitUseCase = saveHabitUseCase,
                    aiRepository = aiRepository
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
