package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import java.time.LocalDate

class ToggleHabitCompletionUseCase(
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider? = null,
    private val onCompletedToday: (Long) -> Unit = {}
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate): Boolean {
        val habit = habitRepository.getHabitById(habitId) ?: return false
        if (habit.isArchived) return false

        val isNowCompleted = habitRepository.toggleHabitCompletion(habitId, date)
        val today = currentDateProvider?.currentDate?.value
        if (isNowCompleted && (today == null || date == today)) {
            onCompletedToday(habitId)
        }
        return isNowCompleted
    }
}
