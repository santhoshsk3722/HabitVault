package com.habitvault.app.presentation.habits

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitWithProgress
import java.time.LocalDate

data class HabitsUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val habits: List<HabitWithProgress> = emptyList(),
    val archivedHabits: List<Habit> = emptyList(),
    val showArchivedSection: Boolean = false,
    val habitPendingArchive: Habit? = null,
    val habitPendingDelete: Habit? = null,
    val progressDialogHabitId: Long? = null,
    val errorMessage: String? = null
) {
    val isSelectedDateToday: Boolean
        get() = selectedDate == today
}
