package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

class ObserveHabitsWithProgressUseCase(
    private val habitRepository: HabitRepository
) {
    operator fun invoke(selectedDate: LocalDate): Flow<List<HabitWithProgress>> = combine(
        habitRepository.observeActiveHabits(),
        habitRepository.observeAllCompletionLogs()
    ) { habits, logs ->
        val logsByHabit = logs.groupBy(
            keySelector = { it.habitId },
            valueTransform = { it.date }
        ).mapValues { (_, dates) -> dates.toSet() }

        habits.map { habit ->
            HabitStreakCalculator.calculateHabitWithProgress(
                habit = habit,
                completedDates = logsByHabit[habit.id].orEmpty(),
                selectedDate = selectedDate
            )
        }
    }
}
