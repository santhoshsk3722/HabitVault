package com.habitvault.app.presentation.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HabitsViewModel(
    observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase,
    private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
    private val deleteHabitUseCase: DeleteHabitUseCase,
    private val currentDateProvider: CurrentDateProvider
) : ViewModel() {

    private val initialToday = currentDateProvider.currentDate.value
    private var lastObservedToday: LocalDate = initialToday
    private val selectedDateFlow = MutableStateFlow(initialToday)
    private val pendingDeleteFlow = MutableStateFlow<Habit?>(null)

    init {
        // When today rolls over (e.g. midnight or resume next morning), advance selectedDate
        // automatically only if the user was viewing the previous "today".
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

    val uiState: StateFlow<HabitsUiState> = combine(
        selectedDateFlow,
        currentDateProvider.currentDate,
        habitsForSelectedDate,
        pendingDeleteFlow
    ) { selectedDate, today, habits, pendingDelete ->
        HabitsUiState(
            selectedDate = selectedDate,
            today = today,
            isLoading = false,
            habits = habits,
            habitPendingDelete = pendingDelete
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

    class Factory(
        private val observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase,
        private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
        private val deleteHabitUseCase: DeleteHabitUseCase,
        private val currentDateProvider: CurrentDateProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HabitsViewModel::class.java)) {
                return HabitsViewModel(
                    observeHabitsWithProgressUseCase = observeHabitsWithProgressUseCase,
                    toggleHabitCompletionUseCase = toggleHabitCompletionUseCase,
                    deleteHabitUseCase = deleteHabitUseCase,
                    currentDateProvider = currentDateProvider
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
