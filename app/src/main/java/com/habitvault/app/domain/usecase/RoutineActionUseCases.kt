package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import java.time.LocalDate

class DeleteRoutineUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(routineId: Long): Boolean =
        habitRepository.deleteRoutineSafely(routineId)
}

class ReorderRoutinesUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(orderedRoutineIds: List<Long>) {
        habitRepository.reorderRoutines(orderedRoutineIds)
    }
}

class AssignHabitToRoutineUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(habitId: Long, routineId: Long?) {
        habitRepository.assignHabitToRoutine(habitId, routineId)
    }
}

class ReorderHabitsInRoutineUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(routineId: Long?, orderedHabitIds: List<Long>) {
        habitRepository.reorderHabitsInRoutine(routineId, orderedHabitIds)
    }
}

class CompleteRoutineUseCase(
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider? = null,
    private val onHabitCompletedToday: (Long) -> Unit = {}
) {
    suspend operator fun invoke(routineId: Long?, date: LocalDate): List<Long> {
        val completedIds = habitRepository.completeEligibleHabitsInRoutine(routineId, date)
        val today = currentDateProvider?.currentDate?.value
        if (completedIds.isNotEmpty() && (today == null || date == today)) {
            completedIds.forEach(onHabitCompletedToday)
        }
        return completedIds
    }
}
