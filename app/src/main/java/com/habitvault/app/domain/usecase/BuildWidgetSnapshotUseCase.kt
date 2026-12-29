package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.widget.WidgetHabitItem
import com.habitvault.app.domain.widget.WidgetSnapshot
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class BuildWidgetSnapshotUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(date: LocalDate): WidgetSnapshot {
        return try {
            val activeHabits = habitRepository.getActiveHabitsSnapshot()
            val allLogs = habitRepository.observeAllCompletionLogs().first()
            val logsByHabit = allLogs.groupBy(
                keySelector = { it.habitId },
                valueTransform = { it.date }
            ).mapValues { (_, dates) -> dates.toSet() }

            buildFromData(
                date = date,
                habits = activeHabits,
                completedDatesByHabit = logsByHabit
            )
        } catch (e: Exception) {
            WidgetSnapshot(
                date = date,
                completedCount = 0,
                totalCount = 0,
                completionPercent = 0,
                habits = emptyList(),
                errorMessage = e.message ?: "Unable to load habits."
            )
        }
    }

    fun buildFromData(
        date: LocalDate,
        habits: List<Habit>,
        completedDatesByHabit: Map<Long, Set<LocalDate>>
    ): WidgetSnapshot {
        val activeHabits = habits.filter { !it.isArchived }
        val completedIdsToday = completedDatesByHabit
            .filterValues { date in it }
            .keys

        val summary = HabitStreakCalculator.calculateDailyProgress(
            date = date,
            habits = activeHabits,
            completedHabitIdsOnDate = completedIdsToday
        )

        val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = minOf(weekStart.plusDays(6), date)

        val items = activeHabits
            .filter { !date.isBefore(it.startDate) && it.frequency.isScheduledOn(date) }
            .sortedWith(
                compareBy<Habit> { it.id in completedIdsToday }
                    .thenBy { it.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY }
                    .thenBy { it.name.lowercase() }
            )
            .map { habit ->
                val validDates = completedDatesByHabit[habit.id].orEmpty()
                val completedThisWeek = validDates.count { logDate ->
                    !logDate.isBefore(weekStart) &&
                        !logDate.isAfter(weekEnd) &&
                        !logDate.isBefore(habit.startDate)
                }
                WidgetHabitItem(
                    habitId = habit.id,
                    name = habit.name,
                    categoryName = habit.categoryName,
                    color = habit.color,
                    isCompletedToday = habit.id in completedIdsToday,
                    frequencyType = habit.frequency.type,
                    completedThisWeek = completedThisWeek,
                    weeklyTargetCount = habit.frequency.weeklyTargetCount
                )
            }

        return WidgetSnapshot(
            date = date,
            completedCount = summary.completedTodayCount,
            totalCount = summary.scheduledTodayCount,
            completionPercent = summary.completionPercent,
            habits = items
        )
    }
}
