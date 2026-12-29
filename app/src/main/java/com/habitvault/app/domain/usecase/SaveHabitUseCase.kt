package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository

sealed interface SaveHabitResult {
    data class Success(val habitId: Long) : SaveHabitResult
    data class ValidationError(
        val nameError: String? = null,
        val scheduleError: String? = null
    ) : SaveHabitResult
}

class SaveHabitUseCase(
    private val habitRepository: HabitRepository,
    private val reminderScheduler: HabitReminderScheduler? = null
) {
    suspend operator fun invoke(
        draft: HabitDraft,
        editingHabitId: Long? = null
    ): SaveHabitResult {
        val trimmedName = draft.name.trim()
        val nameError = if (trimmedName.isEmpty()) "Habit name is required." else null
        val scheduleError = when (draft.frequency.type) {
            HabitFrequencyType.SELECTED_WEEKDAYS ->
                if (draft.frequency.selectedDays.isEmpty()) "Select at least one weekday." else null
            HabitFrequencyType.CUSTOM_WEEKLY ->
                if (draft.frequency.weeklyTargetCount !in 1..7) {
                    "Weekly target must be between 1 and 7 days."
                } else {
                    null
                }
            HabitFrequencyType.DAILY -> null
        }

        if (nameError != null || scheduleError != null) {
            return SaveHabitResult.ValidationError(
                nameError = nameError,
                scheduleError = scheduleError
            )
        }

        val sanitizedDraft = draft.copy(
            name = trimmedName,
            description = draft.description.trim()
        )

        val id = if (editingHabitId == null) {
            habitRepository.createHabit(sanitizedDraft)
        } else {
            habitRepository.updateHabit(editingHabitId, sanitizedDraft)
            editingHabitId
        }

        reminderScheduler?.let { scheduler ->
            val savedHabit = habitRepository.getHabitById(id)
            if (savedHabit != null && !savedHabit.isArchived && savedHabit.reminderTime != null) {
                scheduler.scheduleReminder(savedHabit)
            } else {
                scheduler.cancelReminder(id)
            }
        }

        return SaveHabitResult.Success(id)
    }
}
