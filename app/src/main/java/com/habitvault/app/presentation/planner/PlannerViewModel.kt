package com.habitvault.app.presentation.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.logic.RoutinePlannerGroup
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.model.RoutineTemplate
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.AddProgressEntryUseCase
import com.habitvault.app.domain.usecase.AssignHabitToRoutineUseCase
import com.habitvault.app.domain.usecase.CompleteRoutineUseCase
import com.habitvault.app.domain.usecase.DeleteProgressEntryUseCase
import com.habitvault.app.domain.usecase.DeleteRoutineUseCase
import com.habitvault.app.domain.usecase.ObserveDailyPlannerUseCase
import com.habitvault.app.domain.usecase.ReorderHabitsInRoutineUseCase
import com.habitvault.app.domain.usecase.ReorderRoutinesUseCase
import com.habitvault.app.domain.usecase.SaveRoutineResult
import com.habitvault.app.domain.usecase.SaveRoutineUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.domain.usecase.UpdateProgressEntryUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModel(
    observeDailyPlannerUseCase: ObserveDailyPlannerUseCase,
    private val currentDateProvider: CurrentDateProvider,
    private val saveRoutineUseCase: SaveRoutineUseCase,
    private val deleteRoutineUseCase: DeleteRoutineUseCase,
    private val reorderRoutinesUseCase: ReorderRoutinesUseCase,
    private val assignHabitToRoutineUseCase: AssignHabitToRoutineUseCase,
    private val reorderHabitsInRoutineUseCase: ReorderHabitsInRoutineUseCase,
    private val completeRoutineUseCase: CompleteRoutineUseCase,
    private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
    private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
    private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
    private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
) : ViewModel() {

    private val dialogStateFlow = MutableStateFlow<RoutineEditorDialogState?>(null)
    private val showTemplatesFlow = MutableStateFlow(false)
    private val pendingDeleteFlow = MutableStateFlow<HabitRoutine?>(null)
    private val pendingCompleteFlow = MutableStateFlow<RoutinePlannerGroup?>(null)
    private val pendingMoveHabitFlow = MutableStateFlow<Habit?>(null)
    private val progressDialogHabitIdFlow = MutableStateFlow<Long?>(null)
    private val feedbackFlow = MutableStateFlow<String?>(null)

    private val plannerSnapshotFlow = currentDateProvider.currentDate
        .flatMapLatest { today -> observeDailyPlannerUseCase(today) }

    val uiState: StateFlow<PlannerUiState> = combine(
        combine(currentDateProvider.currentDate, plannerSnapshotFlow) { today, snapshot -> today to snapshot },
        combine(dialogStateFlow, showTemplatesFlow, pendingDeleteFlow) { d, t, del -> Triple(d, t, del) },
        combine(
            combine(pendingCompleteFlow, pendingMoveHabitFlow) { comp, move -> comp to move },
            combine(feedbackFlow, progressDialogHabitIdFlow) { fb, dialogId -> fb to dialogId }
        ) { cm, fd -> cm to fd }
    ) { (today, snapshot), (editorDialog, showTemplates, pendingDelete), (compMove, fbDialog) ->
        val (pendingComplete, pendingMove) = compMove
        val (feedback, dialogHabitId) = fbDialog
        PlannerUiState(
            today = today,
            isLoading = false,
            snapshot = snapshot,
            allRoutines = snapshot.routineGroups.mapNotNull { it.routine },
            editorDialog = editorDialog,
            showTemplatePicker = showTemplates,
            pendingDeleteRoutine = pendingDelete,
            pendingCompleteGroup = pendingComplete,
            pendingMoveHabit = pendingMove,
            progressDialogHabitId = dialogHabitId,
            feedbackMessage = feedback
        )
    }
        .catch { throwable ->
            emit(
                PlannerUiState(
                    today = currentDateProvider.currentDate.value,
                    isLoading = false,
                    errorMessage = throwable.message ?: "Unable to load daily planner."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlannerUiState(
                today = currentDateProvider.currentDate.value,
                isLoading = true
            )
        )

    fun openCreateRoutineDialog() {
        dialogStateFlow.value = RoutineEditorDialogState()
    }

    fun openEditRoutineDialog(routine: HabitRoutine) {
        dialogStateFlow.value = RoutineEditorDialogState(
            editingRoutineId = routine.id,
            name = routine.name,
            description = routine.description,
            icon = routine.icon,
            color = routine.color,
            startTime = routine.startTime,
            endTime = routine.endTime
        )
    }

    fun openTemplatePicker() {
        showTemplatesFlow.value = true
    }

    fun dismissTemplatePicker() {
        showTemplatesFlow.value = false
    }

    fun selectTemplate(template: RoutineTemplate) {
        showTemplatesFlow.value = false
        dialogStateFlow.value = RoutineEditorDialogState(
            name = template.name,
            description = template.description,
            icon = template.icon,
            color = template.color,
            startTime = template.startTime,
            endTime = template.endTime
        )
    }

    fun dismissEditorDialog() {
        dialogStateFlow.value = null
    }

    fun onDialogNameChange(value: String) {
        dialogStateFlow.update { it?.copy(name = value, nameError = null) }
    }

    fun onDialogDescriptionChange(value: String) {
        dialogStateFlow.update { it?.copy(description = value) }
    }

    fun onDialogIconSelected(icon: HabitIcon) {
        dialogStateFlow.update { it?.copy(icon = icon) }
    }

    fun onDialogColorSelected(color: HabitColor) {
        dialogStateFlow.update { it?.copy(color = color) }
    }

    fun onDialogStartTimeChange(time: LocalTime) {
        dialogStateFlow.update { it?.copy(startTime = time, timeError = null) }
    }

    fun onDialogEndTimeChange(time: LocalTime) {
        dialogStateFlow.update { it?.copy(endTime = time, timeError = null) }
    }

    fun saveRoutine() {
        val dialog = dialogStateFlow.value ?: return
        if (dialog.isSaving) return
        dialogStateFlow.update { it?.copy(isSaving = true, nameError = null, timeError = null) }

        viewModelScope.launch {
            val draft = HabitRoutineDraft(
                name = dialog.name,
                description = dialog.description,
                icon = dialog.icon,
                color = dialog.color,
                startTime = dialog.startTime,
                endTime = dialog.endTime
            )
            when (val result = saveRoutineUseCase(draft, dialog.editingRoutineId)) {
                is SaveRoutineResult.Success -> {
                    dialogStateFlow.value = null
                    feedbackFlow.value = if (dialog.editingRoutineId == null) {
                        "Routine created."
                    } else {
                        "Routine updated."
                    }
                }
                is SaveRoutineResult.ValidationError -> {
                    dialogStateFlow.update {
                        it?.copy(
                            isSaving = false,
                            nameError = result.nameError,
                            timeError = result.timeError
                        )
                    }
                }
            }
        }
    }

    fun requestDeleteRoutine(routine: HabitRoutine) {
        pendingDeleteFlow.value = routine
    }

    fun dismissDeleteDialog() {
        pendingDeleteFlow.value = null
    }

    fun confirmDeleteRoutine() {
        val target = pendingDeleteFlow.value ?: return
        pendingDeleteFlow.value = null
        viewModelScope.launch {
            val deleted = deleteRoutineUseCase(target.id)
            if (deleted) {
                feedbackFlow.value = "Deleted \"${target.name}\". Its habits are now unassigned."
            }
        }
    }

    fun moveRoutineUp(routineId: Long) {
        val orderedIds = uiState.value.allRoutines.map { it.id }.toMutableList()
        val index = orderedIds.indexOf(routineId)
        if (index <= 0) return
        orderedIds.swap(index, index - 1)
        viewModelScope.launch { reorderRoutinesUseCase(orderedIds) }
    }

    fun moveRoutineDown(routineId: Long) {
        val orderedIds = uiState.value.allRoutines.map { it.id }.toMutableList()
        val index = orderedIds.indexOf(routineId)
        if (index == -1 || index >= orderedIds.lastIndex) return
        orderedIds.swap(index, index + 1)
        viewModelScope.launch { reorderRoutinesUseCase(orderedIds) }
    }

    fun moveHabitUp(group: RoutinePlannerGroup, habitId: Long) {
        val orderedIds = group.habits.map { it.habit.id }.toMutableList()
        val index = orderedIds.indexOf(habitId)
        if (index <= 0) return
        orderedIds.swap(index, index - 1)
        viewModelScope.launch {
            reorderHabitsInRoutineUseCase(group.routine?.id, orderedIds)
        }
    }

    fun moveHabitDown(group: RoutinePlannerGroup, habitId: Long) {
        val orderedIds = group.habits.map { it.habit.id }.toMutableList()
        val index = orderedIds.indexOf(habitId)
        if (index == -1 || index >= orderedIds.lastIndex) return
        orderedIds.swap(index, index + 1)
        viewModelScope.launch {
            reorderHabitsInRoutineUseCase(group.routine?.id, orderedIds)
        }
    }

    fun requestMoveHabitToRoutine(habit: Habit) {
        pendingMoveHabitFlow.value = habit
    }

    fun dismissMoveHabitDialog() {
        pendingMoveHabitFlow.value = null
    }

    fun assignHabitToRoutine(habitId: Long, routineId: Long?) {
        pendingMoveHabitFlow.value = null
        viewModelScope.launch {
            assignHabitToRoutineUseCase(habitId, routineId)
            feedbackFlow.value = "Updated routine assignment."
        }
    }

    fun toggleHabitCompletion(habitId: Long) {
        val today = currentDateProvider.currentDate.value
        viewModelScope.launch {
            toggleHabitCompletionUseCase(habitId, today)
        }
    }

    fun requestCompleteRoutine(group: RoutinePlannerGroup) {
        if (group.eligibleIncompleteIds.isEmpty()) return
        pendingCompleteFlow.value = group
    }

    fun dismissCompleteRoutineDialog() {
        pendingCompleteFlow.value = null
    }

    fun confirmCompleteRoutine() {
        val group = pendingCompleteFlow.value ?: return
        pendingCompleteFlow.value = null
        val today = currentDateProvider.currentDate.value
        viewModelScope.launch {
            val completedIds = completeRoutineUseCase(group.routine?.id, today)
            val label = group.routine?.name ?: "Unassigned habits"
            feedbackFlow.value = if (completedIds.isEmpty()) {
                "No eligible habits left to complete in \"$label\"."
            } else {
                "Completed ${completedIds.size} habit(s) in \"$label\"."
            }
        }
    }

    fun consumeFeedback() {
        feedbackFlow.value = null
    }

    fun openProgressDialog(habitId: Long) {
        progressDialogHabitIdFlow.value = habitId
    }

    fun dismissProgressDialog() {
        progressDialogHabitIdFlow.value = null
    }

    fun addProgressEntry(habitId: Long, valueScaled: Long, note: String) {
        val useCase = addProgressEntryUseCase ?: return
        val today = currentDateProvider.currentDate.value
        viewModelScope.launch {
            useCase(habitId, today, valueScaled, note)
        }
    }

    fun updateProgressEntry(entryId: Long, valueScaled: Long, note: String) {
        val useCase = updateProgressEntryUseCase ?: return
        viewModelScope.launch {
            useCase(entryId, valueScaled, note)
        }
    }

    fun deleteProgressEntry(entryId: Long) {
        val useCase = deleteProgressEntryUseCase ?: return
        viewModelScope.launch {
            useCase(entryId)
        }
    }

    private fun MutableList<Long>.swap(a: Int, b: Int) {
        val tmp = this[a]
        this[a] = this[b]
        this[b] = tmp
    }

    class Factory(
        private val observeDailyPlannerUseCase: ObserveDailyPlannerUseCase,
        private val currentDateProvider: CurrentDateProvider,
        private val saveRoutineUseCase: SaveRoutineUseCase,
        private val deleteRoutineUseCase: DeleteRoutineUseCase,
        private val reorderRoutinesUseCase: ReorderRoutinesUseCase,
        private val assignHabitToRoutineUseCase: AssignHabitToRoutineUseCase,
        private val reorderHabitsInRoutineUseCase: ReorderHabitsInRoutineUseCase,
        private val completeRoutineUseCase: CompleteRoutineUseCase,
        private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
        private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
        private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
        private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(PlannerViewModel::class.java)) {
                return PlannerViewModel(
                    observeDailyPlannerUseCase = observeDailyPlannerUseCase,
                    currentDateProvider = currentDateProvider,
                    saveRoutineUseCase = saveRoutineUseCase,
                    deleteRoutineUseCase = deleteRoutineUseCase,
                    reorderRoutinesUseCase = reorderRoutinesUseCase,
                    assignHabitToRoutineUseCase = assignHabitToRoutineUseCase,
                    reorderHabitsInRoutineUseCase = reorderHabitsInRoutineUseCase,
                    completeRoutineUseCase = completeRoutineUseCase,
                    toggleHabitCompletionUseCase = toggleHabitCompletionUseCase,
                    addProgressEntryUseCase = addProgressEntryUseCase,
                    updateProgressEntryUseCase = updateProgressEntryUseCase,
                    deleteProgressEntryUseCase = deleteProgressEntryUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
