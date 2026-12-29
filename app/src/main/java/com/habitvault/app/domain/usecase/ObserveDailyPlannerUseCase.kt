package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.DailyPlannerSnapshot
import com.habitvault.app.domain.logic.RoutinePlannerCalculator
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.LocalTime

class ObserveDailyPlannerUseCase(
    private val habitRepository: HabitRepository,
    private val nowTimeProvider: () -> LocalTime = { LocalTime.now() }
) {
    operator fun invoke(date: LocalDate): Flow<DailyPlannerSnapshot> = combine(
        habitRepository.observeRoutines(),
        habitRepository.observeActiveHabits(),
        habitRepository.observeAllCompletionLogs(),
        habitRepository.observeAllProgressEntries()
    ) { routines, habits, logs, entries ->
        val logsByHabit = logs.groupBy(
            keySelector = { it.habitId },
            valueTransform = { it.date }
        ).mapValues { (_, dates) -> dates.toSet() }

        val entriesOnDateByHabit = entries
            .filter { it.date == date }
            .groupBy { it.habitId }

        RoutinePlannerCalculator.calculateDailyPlanner(
            date = date,
            nowTime = nowTimeProvider(),
            routines = routines,
            habits = habits,
            completedDatesByHabit = logsByHabit,
            entriesOnDateByHabit = entriesOnDateByHabit
        )
    }
}
