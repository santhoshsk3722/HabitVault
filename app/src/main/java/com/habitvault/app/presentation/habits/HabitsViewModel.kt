package com.habitvault.app.presentation.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.AddProgressEntryUseCase
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.DeleteProgressEntryUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.domain.usecase.UpdateProgressEntryUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HabitsViewModel(
    observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase,
    private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
    private val deleteHabitUseCase: DeleteHabitUseCase,
    private val currentDateProvider: CurrentDateProvider,
    private val habitRepository: HabitRepository? = null,
    private val setHabitArchivedUseCase: SetHabitArchivedUseCase? = null,
    private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
    private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
    private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
) : ViewModel() {

    private val initialToday = currentDateProvider.currentDate.value
    private var lastObservedToday: LocalDate = initialToday
    private val selectedDateFlow = MutableStateFlow(initialToday)
    private val pendingDeleteFlow = MutableStateFlow<Habit?>(null)
    private val pendingArchiveFlow = MutableStateFlow<Habit?>(null)
    private val showArchivedFlow = MutableStateFlow(false)
    private val progressDialogHabitIdFlow = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            currentDateProvider.currentDate.collect { newToday ->
                val previousToday = lastObservedToday
                lastObservedToday = newToday
                if (selectedDateFlow.value == previousToday && newToday != previousToday) {
                    selectedDateFlow.value = newToday
                }
            }
        }
    }

    private val habitsForSelectedDate = selectedDateFlow.flatMapLatest { date ->
        observeHabitsWithProgressUseCase(date)
    }

    private val archivedHabitsFlow = habitRepository?.observeAllHabits()
        ?.map { all -> all.filter { it.isArchived } }
        ?: flowOf(emptyList())

    val uiState: StateFlow<HabitsUiState> = combine(
        combine(selectedDateFlow, currentDateProvider.currentDate, habitsForSelectedDate) { d, t, h ->
            Triple(d, t, h)
        },
        combine(archivedHabitsFlow, showArchivedFlow) { a, s -> a to s },
        combine(pendingArchiveFlow, pendingDeleteFlow, progressDialogHabitIdFlow) { pa, pd, dialogId ->
            Triple(pa, pd, dialogId)
        }
    ) { (selectedDate, today, habits), (archived, showArchived), (pendingArchive, pendingDelete, dialogHabitId) ->
        HabitsUiState(
            selectedDate = selectedDate,
            today = today,
            isLoading = false,
            habits = habits,
            archivedHabits = archived,
            showArchivedSection = showArchived,
            habitPendingArchive = pendingArchive,
            habitPendingDelete = pendingDelete,
            progressDialogHabitId = dialogHabitId
        )
    }
        .catch { throwable ->
            emit(
                HabitsUiState(
                    selectedDate = selectedDateFlow.value,
                    today = currentDateProvider.currentDate.value,
                    isLoading = false,
                    errorMessage = throwable.message ?: "Unable to load habits."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HabitsUiState(
                selectedDate = initialToday,
                today = initialToday,
                isLoading = true
            )
        )

    fun selectDate(date: LocalDate) {
        selectedDateFlow.value = date
    }

    fun selectPreviousDay() {
        selectedDateFlow.value = selectedDateFlow.value.minusDays(1)
    }

    fun selectNextDay() {
        selectedDateFlow.value = selectedDateFlow.value.plusDays(1)
    }

    fun jumpToToday() {
        selectedDateFlow.value = currentDateProvider.currentDate.value
    }

    fun toggleHabitCompletion(habitId: Long) {
        val targetDate = selectedDateFlow.value
        viewModelScope.launch {
            toggleHabitCompletionUseCase(habitId, targetDate)
        }
    }

    fun toggleShowArchived() {
        showArchivedFlow.value = !showArchivedFlow.value
    }

    fun requestArchiveHabit(habit: Habit) {
        pendingArchiveFlow.value = habit
    }

    fun dismissArchiveDialog() {
        pendingArchiveFlow.value = null
    }

    fun confirmArchiveHabit() {
        val target = pendingArchiveFlow.value ?: return
        val useCase = setHabitArchivedUseCase ?: return
        pendingArchiveFlow.value = null
        viewModelScope.launch {
            useCase(target.id, archived = true)
        }
    }

    fun unarchiveHabit(habitId: Long) {
        val useCase = setHabitArchivedUseCase ?: return
        viewModelScope.launch {
            useCase(habitId, archived = false)
        }
    }

    fun requestDeleteHabit(habit: Habit) {
        pendingDeleteFlow.value = habit
    }

    fun dismissDeleteDialog() {
        pendingDeleteFlow.value = null
    }

    fun confirmDeleteHabit() {
        val target = pendingDeleteFlow.value ?: return
        pendingDeleteFlow.value = null
        viewModelScope.launch {
            deleteHabitUseCase(target.id)
        }
    }

    fun openProgressDialog(habitId: Long) {
        progressDialogHabitIdFlow.value = habitId
    }

    fun dismissProgressDialog() {
        progressDialogHabitIdFlow.value = null
    }

    fun addProgressEntry(habitId: Long, valueScaled: Long, note: String) {
        val useCase = addProgressEntryUseCase ?: return
        val targetDate = selectedDateFlow.value
        viewModelScope.launch {
            useCase(habitId, targetDate, valueScaled, note)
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

    class Factory(
        private val observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase,
        private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
        private val deleteHabitUseCase: DeleteHabitUseCase,
        private val currentDateProvider: CurrentDateProvider,
        private val habitRepository: HabitRepository,
        private val setHabitArchivedUseCase: SetHabitArchivedUseCase,
        private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
        private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
        private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HabitsViewModel::class.java)) {
                return HabitsViewModel(
                    observeHabitsWithProgressUseCase = observeHabitsWithProgressUseCase,
                    toggleHabitCompletionUseCase = toggleHabitCompletionUseCase,
                    deleteHabitUseCase = deleteHabitUseCase,
                    currentDateProvider = currentDateProvider,
                    habitRepository = habitRepository,
                    setHabitArchivedUseCase = setHabitArchivedUseCase,
                    addProgressEntryUseCase = addProgressEntryUseCase,
                    updateProgressEntryUseCase = updateProgressEntryUseCase,
                    deleteProgressEntryUseCase = deleteProgressEntryUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
