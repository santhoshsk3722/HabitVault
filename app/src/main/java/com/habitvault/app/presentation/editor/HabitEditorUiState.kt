package com.habitvault.app.presentation.editor

import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitTrackingType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class HabitEditorUiState(
    val editingHabitId: Long? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val name: String = "",
    val description: String = "",
    val categories: List<HabitCategory> = emptyList(),
    val selectedCategoryId: Long = 1L,
    val routines: List<HabitRoutine> = emptyList(),
    val selectedRoutineId: Long? = null,
    val icon: HabitIcon = HabitIcon.CHECK,
    val color: HabitColor = HabitColor.TEAL,
    val frequencyType: HabitFrequencyType = HabitFrequencyType.DAILY,
    val selectedDays: Set<DayOfWeek> = HabitFrequency.ALL_DAYS,
    val weeklyTargetCount: Int = 3,
    val reminderEnabled: Boolean = false,
    val reminderTime: LocalTime = LocalTime.of(9, 0),
    val startDate: LocalDate = LocalDate.now(),
    val trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
    val targetValueInput: String = "",
    val targetUnitInput: String = "ml",
    val targetDescription: String = "",
    val nameError: String? = null,
    val scheduleError: String? = null,
    val targetError: String? = null,
    val showDeleteDialog: Boolean = false,
    val finished: Boolean = false
) {
    val isEditMode: Boolean
        get() = editingHabitId != null
}
