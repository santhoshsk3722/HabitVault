package com.habitvault.app.presentation.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.SaveHabitResult
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class HabitEditorViewModel(
    private val editingHabitId: Long?,
    private val habitRepository: HabitRepository,
    private val saveHabitUseCase: SaveHabitUseCase,
    private val deleteHabitUseCase: DeleteHabitUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HabitEditorUiState(
            editingHabitId = editingHabitId,
            isLoading = true
        )
    )
    val uiState: StateFlow<HabitEditorUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
        observeCategories()
        observeRoutines()
    }

    private fun observeRoutines() {
        viewModelScope.launch {
            habitRepository.observeRoutines().collect { routines ->
                _uiState.update { current ->
                    val validRoutineId = current.selectedRoutineId?.takeIf { id ->
                        routines.any { it.id == id }
                    }
                    current.copy(routines = routines, selectedRoutineId = validRoutineId)
                }
            }
        }
    }

    private fun observeCategories() {
        viewModelScope.launch {
            habitRepository.observeCategories().collect { categories ->
                _uiState.update { current ->
                    val validSelected = if (categories.any { it.id == current.selectedCategoryId }) {
                        current.selectedCategoryId
                    } else {
                        categories.firstOrNull()?.id ?: current.selectedCategoryId
                    }
                    current.copy(
                        categories = categories,
                        selectedCategoryId = validSelected
                    )
                }
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val categories = habitRepository.observeCategories().first()
            val routines = habitRepository.observeRoutines().first()
            val defaultCategoryId = categories.firstOrNull()?.id ?: 1L
            val existingHabit = editingHabitId?.let { id ->
                habitRepository.observeHabitById(id).first()
            }

            if (existingHabit != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        categories = categories,
                        routines = routines,
                        selectedRoutineId = existingHabit.routineId,
                        name = existingHabit.name,
                        description = existingHabit.description,
                        selectedCategoryId = existingHabit.categoryId,
                        icon = existingHabit.icon,
                        color = existingHabit.color,
                        frequencyType = existingHabit.frequency.type,
                        selectedDays = existingHabit.frequency.selectedDays,
                        weeklyTargetCount = existingHabit.frequency.weeklyTargetCount.coerceIn(1, 7),
                        reminderEnabled = existingHabit.reminderTime != null,
                        reminderTime = existingHabit.reminderTime ?: LocalTime.of(9, 0),
                        startDate = existingHabit.startDate,
                        trackingType = existingHabit.trackingType,
                        targetValueInput = existingHabit.targetValueScaled?.let {
                            HabitProgressFormat.formatScaledInput(existingHabit.trackingType, it)
                        }.orEmpty(),
                        targetUnitInput = existingHabit.targetUnit.ifBlank {
                            if (existingHabit.trackingType == HabitTrackingType.DURATION) "min" else "ml"
                        },
                        targetDescription = existingHabit.targetDescription
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        categories = categories,
                        routines = routines,
                        selectedCategoryId = defaultCategoryId
                    )
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun onCategorySelected(categoryId: Long) {
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun onRoutineSelected(routineId: Long?) {
        _uiState.update { it.copy(selectedRoutineId = routineId) }
    }

    fun onIconSelected(icon: HabitIcon) {
        _uiState.update { it.copy(icon = icon) }
    }

    fun onColorSelected(color: HabitColor) {
        _uiState.update { it.copy(color = color) }
    }

    fun onFrequencyTypeSelected(type: HabitFrequencyType) {
        _uiState.update { current ->
            val days = if (type == HabitFrequencyType.SELECTED_WEEKDAYS && current.selectedDays.isEmpty()) {
                HabitFrequency.ALL_DAYS
            } else {
                current.selectedDays
            }
            val target = when (type) {
                HabitFrequencyType.DAILY -> 7
                HabitFrequencyType.SELECTED_WEEKDAYS -> days.size.coerceIn(1, 7)
                HabitFrequencyType.CUSTOM_WEEKLY -> current.weeklyTargetCount.coerceIn(1, 6)
            }
            current.copy(
                frequencyType = type,
                selectedDays = days,
                weeklyTargetCount = target,
                scheduleError = null
            )
        }
    }

    fun onToggleWeekday(day: DayOfWeek) {
        _uiState.update { current ->
            val updated = current.selectedDays.toMutableSet()
            if (day in updated) updated.remove(day) else updated.add(day)
            current.copy(selectedDays = updated, scheduleError = null)
        }
    }

    fun onWeeklyTargetChange(delta: Int) {
        _uiState.update { current ->
            current.copy(
                weeklyTargetCount = (current.weeklyTargetCount + delta).coerceIn(1, 7),
                scheduleError = null
            )
        }
    }

    fun onReminderEnabledChange(enabled: Boolean) {
        _uiState.update { it.copy(reminderEnabled = enabled) }
    }

    fun onReminderTimeChange(time: LocalTime) {
        _uiState.update { it.copy(reminderTime = time, reminderEnabled = true) }
    }

    fun onStartDateChange(date: LocalDate) {
        _uiState.update { it.copy(startDate = date) }
    }

    fun onTrackingTypeSelected(type: HabitTrackingType) {
        _uiState.update { current ->
            val defaultUnit = when (type) {
                HabitTrackingType.DURATION -> "min"
                HabitTrackingType.NUMERIC -> current.targetUnitInput.ifBlank { "ml" }.takeUnless { it == "min" } ?: "ml"
                HabitTrackingType.STANDARD -> current.targetUnitInput
            }
            val defaultTarget = when (type) {
                HabitTrackingType.DURATION -> current.targetValueInput.ifBlank { "30" }
                HabitTrackingType.NUMERIC -> current.targetValueInput.ifBlank { "10" }
                HabitTrackingType.STANDARD -> current.targetValueInput
            }
            current.copy(
                trackingType = type,
                targetUnitInput = defaultUnit,
                targetValueInput = defaultTarget,
                targetError = null
            )
        }
    }

    fun onTargetValueChange(value: String) {
        _uiState.update { it.copy(targetValueInput = value, targetError = null) }
    }

    fun onTargetUnitChange(value: String) {
        _uiState.update { it.copy(targetUnitInput = value, targetError = null) }
    }

    fun onTargetDescriptionChange(value: String) {
        _uiState.update { it.copy(targetDescription = value) }
    }

    fun save() {
        val current = _uiState.value
        if (current.isSaving) return

        val frequency = HabitFrequency(
            type = current.frequencyType,
            selectedDays = when (current.frequencyType) {
                HabitFrequencyType.DAILY -> HabitFrequency.ALL_DAYS
                HabitFrequencyType.SELECTED_WEEKDAYS -> current.selectedDays
                HabitFrequencyType.CUSTOM_WEEKLY -> HabitFrequency.ALL_DAYS
            },
            weeklyTargetCount = when (current.frequencyType) {
                HabitFrequencyType.DAILY -> 7
                HabitFrequencyType.SELECTED_WEEKDAYS -> current.selectedDays.size.coerceIn(1, 7)
                HabitFrequencyType.CUSTOM_WEEKLY -> current.weeklyTargetCount
            }
        )

        val parsedTargetScaled: Long? = when (current.trackingType) {
            HabitTrackingType.STANDARD -> null
            HabitTrackingType.NUMERIC -> HabitProgressFormat.parseNumericToScaled(current.targetValueInput)
            HabitTrackingType.DURATION -> HabitProgressFormat.parseDurationMinutesToSeconds(current.targetValueInput)
        }

        val draft = HabitDraft(
            name = current.name,
            description = current.description,
            categoryId = current.selectedCategoryId,
            icon = current.icon,
            color = current.color,
            frequency = frequency,
            reminderTime = if (current.reminderEnabled) current.reminderTime else null,
            startDate = current.startDate,
            routineId = current.selectedRoutineId,
            trackingType = current.trackingType,
            targetValueScaled = parsedTargetScaled,
            targetUnit = when (current.trackingType) {
                HabitTrackingType.STANDARD -> ""
                HabitTrackingType.DURATION -> "min"
                HabitTrackingType.NUMERIC -> current.targetUnitInput
            },
            targetDescription = current.targetDescription
        )

        _uiState.update { it.copy(isSaving = true, nameError = null, scheduleError = null, targetError = null) }

        viewModelScope.launch {
            when (val result = saveHabitUseCase(draft, editingHabitId)) {
                is SaveHabitResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, finished = true) }
                }
                is SaveHabitResult.ValidationError -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            nameError = result.nameError,
                            scheduleError = result.scheduleError,
                            targetError = result.targetError
                        )
                    }
                }
            }
        }
    }

    fun requestDelete() {
        _uiState.update { it.copy(showDeleteDialog = true) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialog = false) }
    }

    fun confirmDelete() {
        val id = editingHabitId ?: return
        _uiState.update { it.copy(showDeleteDialog = false, isSaving = true) }
        viewModelScope.launch {
            deleteHabitUseCase(id)
            _uiState.update { it.copy(isSaving = false, finished = true) }
        }
    }

    class Factory(
        private val editingHabitId: Long?,
        private val habitRepository: HabitRepository,
        private val saveHabitUseCase: SaveHabitUseCase,
        private val deleteHabitUseCase: DeleteHabitUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HabitEditorViewModel::class.java)) {
                return HabitEditorViewModel(
                    editingHabitId = editingHabitId,
                    habitRepository = habitRepository,
                    saveHabitUseCase = saveHabitUseCase,
                    deleteHabitUseCase = deleteHabitUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
