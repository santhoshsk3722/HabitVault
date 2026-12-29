package com.habitvault.app.presentation.dashboard

import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.HabitWithProgress
import java.time.LocalDate

data class DashboardUiState(
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val summary: DailyProgressSummary = DailyProgressSummary(
        date = today,
        totalActiveHabits = 0,
        scheduledTodayCount = 0,
        completedTodayCount = 0,
        completionPercent = 0
    ),
    val todayHabits: List<HabitWithProgress> = emptyList(),
    val otherActiveHabitsCount: Int = 0,
    val progressDialogHabitId: Long? = null,
    val errorMessage: String? = null
)
