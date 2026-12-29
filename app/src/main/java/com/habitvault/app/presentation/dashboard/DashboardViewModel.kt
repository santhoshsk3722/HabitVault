package com.habitvault.app.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    observeDashboardSummaryUseCase: ObserveDashboardSummaryUseCase,
    private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
    private val currentDateProvider: CurrentDateProvider
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = currentDateProvider.currentDate
        .flatMapLatest { today ->
            observeDashboardSummaryUseCase(today).map { snapshot ->
                DashboardUiState(
                    today = today,
                    isLoading = false,
                    summary = snapshot.summary,
                    todayHabits = snapshot.todayHabits,
                    otherActiveHabitsCount = snapshot.otherActiveHabitsCount
                )
            }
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

    class Factory(
        private val observeDashboardSummaryUseCase: ObserveDashboardSummaryUseCase,
        private val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase,
        private val currentDateProvider: CurrentDateProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
                return DashboardViewModel(
                    observeDashboardSummaryUseCase = observeDashboardSummaryUseCase,
                    toggleHabitCompletionUseCase = toggleHabitCompletionUseCase,
                    currentDateProvider = currentDateProvider
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
