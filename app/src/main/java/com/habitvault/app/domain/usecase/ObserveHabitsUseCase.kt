package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow

class ObserveHabitsUseCase(
    private val habitRepository: HabitRepository
) {
    operator fun invoke(): Flow<List<Habit>> = habitRepository.observeActiveHabits()
}
