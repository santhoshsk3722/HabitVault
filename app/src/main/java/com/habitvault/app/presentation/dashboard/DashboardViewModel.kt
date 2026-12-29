package com.habitvault.app.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.AddProgressEntryUseCase
import com.habitvault.app.domain.usecase.DeleteProgressEntryUseCase
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    observeDashboardSummaryUseCase: ObserveDashboardSummaryUseCase,
    private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
    private val currentDateProvider: CurrentDateProvider,
    private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
    private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
    private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
) : ViewModel() {

    private val progressDialogHabitIdFlow = MutableStateFlow<Long?>(null)

    private val snapshotFlow = currentDateProvider.currentDate
        .flatMapLatest { today ->
            observeDashboardSummaryUseCase(today)
        }

    val uiState: StateFlow<DashboardUiState> = combine(
        currentDateProvider.currentDate,
        snapshotFlow,
        progressDialogHabitIdFlow
    ) { today, snapshot, dialogHabitId ->
        DashboardUiState(
            today = today,
            isLoading = false,
            summary = snapshot.summary,
            todayHabits = snapshot.todayHabits,
            otherActiveHabitsCount = snapshot.otherActiveHabitsCount,
            progressDialogHabitId = dialogHabitId
        )
    }
        .catch { throwable ->
            emit(
                DashboardUiState(
                    today = currentDateProvider.currentDate.value,
                    isLoading = false,
                    errorMessage = throwable.message ?: "Unable to load dashboard."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(
                today = currentDateProvider.currentDate.value,
                isLoading = true
            )
        )

    fun toggleHabitCompletion(habitId: Long) {
        val activeToday = currentDateProvider.currentDate.value
        viewModelScope.launch {
            toggleHabitCompletionUseCase(habitId, activeToday)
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

    class Factory(
        private val observeDashboardSummaryUseCase: ObserveDashboardSummaryUseCase,
        private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
        private val currentDateProvider: CurrentDateProvider,
        private val addProgressEntryUseCase: AddProgressEntryUseCase? = null,
        private val updateProgressEntryUseCase: UpdateProgressEntryUseCase? = null,
        private val deleteProgressEntryUseCase: DeleteProgressEntryUseCase? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
                return DashboardViewModel(
                    observeDashboardSummaryUseCase = observeDashboardSummaryUseCase,
                    toggleHabitCompletionUseCase = toggleHabitCompletionUseCase,
                    currentDateProvider = currentDateProvider,
                    addProgressEntryUseCase = addProgressEntryUseCase,
                    updateProgressEntryUseCase = updateProgressEntryUseCase,
                    deleteProgressEntryUseCase = deleteProgressEntryUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
