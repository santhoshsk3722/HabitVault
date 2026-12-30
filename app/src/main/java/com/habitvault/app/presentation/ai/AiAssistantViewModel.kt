package com.habitvault.app.presentation.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.ai.AiHabitSuggestion
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiRepository
import com.habitvault.app.domain.ai.AiResult
import com.habitvault.app.domain.ai.AiRoutineSuggestion
import com.habitvault.app.domain.ai.GenerateHabitSuggestionsUseCase
import com.habitvault.app.domain.ai.GenerateProductivityAdviceUseCase
import com.habitvault.app.domain.ai.GenerateRoutineSuggestionsUseCase
import com.habitvault.app.domain.ai.GenerateWeeklyInsightsUseCase
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import com.habitvault.app.domain.usecase.SaveRoutineResult
import com.habitvault.app.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AiAssistantViewModel(
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider,
    private val aiRepository: AiRepository,
    private val generateHabitSuggestionsUseCase: GenerateHabitSuggestionsUseCase,
    private val generateRoutineSuggestionsUseCase: GenerateRoutineSuggestionsUseCase,
    private val generateWeeklyInsightsUseCase: GenerateWeeklyInsightsUseCase,
    private val generateProductivityAdviceUseCase: GenerateProductivityAdviceUseCase,
    private val saveHabitUseCase: SaveHabitUseCase,
    private val saveRoutineUseCase: SaveRoutineUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AiAssistantUiState(
            preferences = aiRepository.getPreferences(),
            configuration = aiRepository.getConfiguration()
        )
    )
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                currentDateProvider.currentDate,
                habitRepository.observeAllHabits(),
                habitRepository.observeRoutines(),
                habitRepository.observeAllCompletionLogs(),
                habitRepository.observeAllProgressEntries()
            ) { today, habits, routines, logs, entries ->
                val completedByHabit = logs.groupBy { it.habitId }
                    .mapValues { (_, list) -> list.map { it.date }.toSet() }
                val entriesByHabit = entries.groupBy { it.habitId }
                generateWeeklyInsightsUseCase.buildLocalReport(
                    today = today,
                    habits = habits,
                    routines = routines,
                    completedDatesByHabit = completedByHabit,
                    progressEntriesByHabit = entriesByHabit
                )
            }.collect { report ->
                _uiState.update { it.copy(isLoadingReport = false, localReport = report) }
            }
        }
    }

    fun selectTab(tab: AiAssistantTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updatePreferences(transform: (AiPreferences) -> AiPreferences) {
        val updated = transform(aiRepository.getPreferences())
        aiRepository.savePreferences(updated)
        _uiState.update {
            it.copy(
                preferences = updated,
                configuration = aiRepository.getConfiguration(),
                feedbackMessage = "Preferences saved."
            )
        }
    }

    fun resetPreferences() {
        aiRepository.resetPreferences()
        _uiState.update {
            it.copy(
                preferences = aiRepository.getPreferences(),
                configuration = aiRepository.getConfiguration(),
                feedbackMessage = "AI preferences reset to default."
            )
        }
    }

    fun saveApiKey(rawKey: String) {
        try {
            aiRepository.saveApiKey(rawKey)
            _uiState.update {
                it.copy(
                    configuration = aiRepository.getConfiguration(),
                    connectionStatusMessage = null,
                    feedbackMessage = "API credential encrypted and stored in Android Keystore."
                )
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = "Unable to store credential securely: ${e.message ?: "Keystore unavailable."}")
            }
        }
    }

    fun removeApiKey() {
        aiRepository.removeApiKey()
        _uiState.update {
            it.copy(
                configuration = aiRepository.getConfiguration(),
                connectionStatusMessage = "Credential removed.",
                feedbackMessage = "Stored API credential removed."
            )
        }
    }

    fun testConnection() {
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null, connectionStatusMessage = null) }
        viewModelScope.launch {
            when (val res = aiRepository.testConnection()) {
                is AiResult.Success -> _uiState.update {
                    it.copy(isCloudBusy = false, connectionStatusMessage = res.value)
                }
                is AiResult.Failure -> _uiState.update {
                    it.copy(isCloudBusy = false, errorMessage = res.error.message, connectionStatusMessage = res.error.message)
                }
            }
        }
    }

    fun generateHabits(prompt: String) {
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = generateHabitSuggestionsUseCase(prompt, _uiState.value.preferences)) {
                is AiResult.Success -> _uiState.update {
                    it.copy(isCloudBusy = false, habitSuggestions = res.value)
                }
                is AiResult.Failure -> _uiState.update {
                    it.copy(isCloudBusy = false, errorMessage = res.error.message)
                }
            }
        }
    }

    fun rejectHabitSuggestion(id: String) {
        _uiState.update { state ->
            state.copy(habitSuggestions = state.habitSuggestions.filterNot { it.id == id })
        }
    }

    fun approveHabitSuggestion(suggestion: AiHabitSuggestion, editedName: String, editedDescription: String) {
        viewModelScope.launch {
            val today = currentDateProvider.currentDate.value
            val draft = HabitDraft(
                name = editedName.trim(),
                description = editedDescription.trim(),
                categoryId = 1L,
                icon = HabitIcon.STAR,
                color = HabitColor.TEAL,
                frequency = HabitFrequency(
                    type = suggestion.frequencyType,
                    selectedDays = suggestion.selectedWeekdays,
                    weeklyTargetCount = suggestion.weeklyTargetCount
                ),
                reminderTime = suggestion.suggestedReminderTime,
                startDate = today,
                trackingType = suggestion.trackingType,
                targetValueScaled = suggestion.targetValueScaled,
                targetUnit = suggestion.targetUnit
            )
            when (val res = saveHabitUseCase(draft)) {
                is SaveHabitResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            habitSuggestions = state.habitSuggestions.filterNot { it.id == suggestion.id },
                            feedbackMessage = "Added \"${draft.name}\" to your habits."
                        )
                    }
                }
                is SaveHabitResult.ValidationError -> {
                    val msg = res.nameError ?: res.scheduleError ?: res.targetError ?: "Invalid habit details."
                    _uiState.update { it.copy(errorMessage = msg) }
                }
            }
        }
    }

    fun generateRoutine(prompt: String) {
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = generateRoutineSuggestionsUseCase(prompt, _uiState.value.preferences)) {
                is AiResult.Success -> _uiState.update {
                    it.copy(isCloudBusy = false, routineSuggestion = res.value)
                }
                is AiResult.Failure -> _uiState.update {
                    it.copy(isCloudBusy = false, errorMessage = res.error.message)
                }
            }
        }
    }

    fun rejectRoutineSuggestion() {
        _uiState.update { it.copy(routineSuggestion = null) }
    }

    fun approveRoutineSuggestion(suggestion: AiRoutineSuggestion, editedName: String, editedDescription: String) {
        viewModelScope.launch {
            val draft = HabitRoutineDraft(
                name = editedName.trim(),
                description = editedDescription.trim(),
                icon = HabitIcon.STAR,
                color = HabitColor.TEAL,
                startTime = suggestion.startTime,
                endTime = suggestion.endTime
            )
            when (val res = saveRoutineUseCase(draft)) {
                is SaveRoutineResult.Success -> {
                    _uiState.update {
                        it.copy(
                            routineSuggestion = null,
                            feedbackMessage = "Created routine \"${draft.name}\"."
                        )
                    }
                }
                is SaveRoutineResult.ValidationError -> {
                    _uiState.update {
                        it.copy(errorMessage = res.nameError ?: res.timeError ?: "Invalid routine details.")
                    }
                }
            }
        }
    }

    fun askCoach(question: String) {
        val report = _uiState.value.localReport ?: return
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = generateProductivityAdviceUseCase(question, report, _uiState.value.preferences)) {
                is AiResult.Success -> _uiState.update {
                    it.copy(isCloudBusy = false, coachAnswer = res.value)
                }
                is AiResult.Failure -> _uiState.update {
                    it.copy(isCloudBusy = false, errorMessage = res.error.message)
                }
            }
        }
    }

    fun generateCloudWeeklySummary() {
        val report = _uiState.value.localReport ?: return
        if (_uiState.value.isCloudBusy) return
        _uiState.update { it.copy(isCloudBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = generateWeeklyInsightsUseCase.generateCloudSummary(report, _uiState.value.preferences)) {
                is AiResult.Success -> _uiState.update {
                    it.copy(isCloudBusy = false, weeklySummary = res.value)
                }
                is AiResult.Failure -> _uiState.update {
                    it.copy(isCloudBusy = false, errorMessage = res.error.message)
                }
            }
        }
    }

    fun clearAiSuggestions() {
        _uiState.update {
            it.copy(
                habitSuggestions = emptyList(),
                routineSuggestion = null,
                coachAnswer = null,
                weeklySummary = null,
                feedbackMessage = "Cleared AI-generated suggestions."
            )
        }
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
        private val aiRepository: AiRepository,
        private val generateHabitSuggestionsUseCase: GenerateHabitSuggestionsUseCase,
        private val generateRoutineSuggestionsUseCase: GenerateRoutineSuggestionsUseCase,
        private val generateWeeklyInsightsUseCase: GenerateWeeklyInsightsUseCase,
        private val generateProductivityAdviceUseCase: GenerateProductivityAdviceUseCase,
        private val saveHabitUseCase: SaveHabitUseCase,
        private val saveRoutineUseCase: SaveRoutineUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AiAssistantViewModel::class.java)) {
                return AiAssistantViewModel(
                    habitRepository = habitRepository,
                    currentDateProvider = currentDateProvider,
                    aiRepository = aiRepository,
                    generateHabitSuggestionsUseCase = generateHabitSuggestionsUseCase,
                    generateRoutineSuggestionsUseCase = generateRoutineSuggestionsUseCase,
                    generateWeeklyInsightsUseCase = generateWeeklyInsightsUseCase,
                    generateProductivityAdviceUseCase = generateProductivityAdviceUseCase,
                    saveHabitUseCase = saveHabitUseCase,
                    saveRoutineUseCase = saveRoutineUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
