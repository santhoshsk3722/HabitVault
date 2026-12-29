package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.HabitRepository
import java.time.LocalDate

class ToggleHabitCompletionUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate): Boolean =
        habitRepository.toggleHabitCompletion(habitId, date)
}
