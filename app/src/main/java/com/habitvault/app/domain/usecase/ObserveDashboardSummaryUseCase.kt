package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

data class DashboardSnapshot(
    val summary: DailyProgressSummary,
    val todayHabits: List<HabitWithProgress>,
    val otherActiveHabitsCount: Int
)

class ObserveDashboardSummaryUseCase(
    private val habitRepository: HabitRepository
) {
    operator fun invoke(date: LocalDate): Flow<DashboardSnapshot> = combine(
        habitRepository.observeActiveHabits(),
        habitRepository.observeAllCompletionLogs()
    ) { habits, logs ->
        val logsByHabit = logs.groupBy(
            keySelector = { it.habitId },
            valueTransform = { it.date }
        ).mapValues { (_, dates) -> dates.toSet() }

        val completedIdsToday = logsByHabit
            .filterValues { date in it }
            .keys

        val summary = HabitStreakCalculator.calculateDailyProgress(
            date = date,
            habits = habits,
            completedHabitIdsOnDate = completedIdsToday
        )

        val allWithProgress = habits.map { habit ->
            HabitStreakCalculator.calculateHabitWithProgress(
                habit = habit,
                completedDates = logsByHabit[habit.id].orEmpty(),
                selectedDate = date
            )
        }

        val todayHabits = allWithProgress.filter { it.isScheduledOnSelectedDate }
        val otherCount = allWithProgress.size - todayHabits.size

        DashboardSnapshot(
            summary = summary,
            todayHabits = todayHabits,
            otherActiveHabitsCount = otherCount
        )
    }
}
