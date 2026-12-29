package com.habitvault.app.presentation.planner

import com.habitvault.app.domain.logic.DailyPlannerSnapshot
import com.habitvault.app.domain.logic.RoutinePlannerGroup
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutine
import java.time.LocalDate
import java.time.LocalTime

data class RoutineEditorDialogState(
    val editingRoutineId: Long? = null,
    val name: String = "",
    val description: String = "",
    val icon: HabitIcon = HabitIcon.STAR,
    val color: HabitColor = HabitColor.TEAL,
    val startTime: LocalTime = LocalTime.of(6, 0),
    val endTime: LocalTime = LocalTime.of(9, 0),
    val nameError: String? = null,
    val timeError: String? = null,
    val isSaving: Boolean = false
)

data class PlannerUiState(
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val snapshot: DailyPlannerSnapshot? = null,
    val allRoutines: List<HabitRoutine> = emptyList(),
    val editorDialog: RoutineEditorDialogState? = null,
    val showTemplatePicker: Boolean = false,
    val pendingDeleteRoutine: HabitRoutine? = null,
    val pendingCompleteGroup: RoutinePlannerGroup? = null,
    val pendingMoveHabit: Habit? = null,
    val progressDialogHabitId: Long? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)
