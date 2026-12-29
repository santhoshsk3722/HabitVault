package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import java.time.LocalDate

class AddProgressEntryUseCase(
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider? = null,
    private val onTargetCompletedToday: (Long) -> Unit = {}
) {
    suspend operator fun invoke(
        habitId: Long,
        date: LocalDate,
        valueScaled: Long,
        note: String = ""
    ): Pair<Long, Boolean> {
        val (entryId, newlyCompleted) = habitRepository.addProgressEntry(
            habitId = habitId,
            date = date,
            valueScaled = valueScaled,
            note = note
        )
        val today = currentDateProvider?.currentDate?.value
        if (newlyCompleted && (today == null || date == today)) {
            onTargetCompletedToday(habitId)
        }
        return entryId to newlyCompleted
    }
}

class UpdateProgressEntryUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(
        entryId: Long,
        valueScaled: Long,
        note: String
    ): Boolean = habitRepository.updateProgressEntry(entryId, valueScaled, note)
}

class DeleteProgressEntryUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(entryId: Long): Boolean =
        habitRepository.deleteProgressEntry(entryId)
}
