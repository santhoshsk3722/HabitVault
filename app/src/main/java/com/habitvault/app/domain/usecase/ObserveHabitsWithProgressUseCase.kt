package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.HabitProgressCalculator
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
        habitRepository.observeAllCompletionLogs(),
        habitRepository.observeAllProgressEntries()
    ) { habits, logs, entries ->
        val logsByHabit = logs.groupBy(
            keySelector = { it.habitId },
            valueTransform = { it.date }
        ).mapValues { (_, dates) -> dates.toSet() }

        val entriesOnDateByHabit = entries
            .filter { it.date == selectedDate }
            .groupBy { it.habitId }

        habits.map { habit ->
            val base = HabitStreakCalculator.calculateHabitWithProgress(
                habit = habit,
                completedDates = logsByHabit[habit.id].orEmpty(),
                selectedDate = selectedDate
            )
            val habitEntries = entriesOnDateByHabit[habit.id].orEmpty()
            val summary = HabitProgressCalculator.calculateDailySummary(
                habit = habit,
                entries = habitEntries,
                date = selectedDate
            )
            base.copy(
                measurableProgress = summary,
                entriesOnSelectedDate = habitEntries
            )
        }
    }
}
