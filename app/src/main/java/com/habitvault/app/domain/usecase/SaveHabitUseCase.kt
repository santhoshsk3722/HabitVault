package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository

sealed interface SaveHabitResult {
    data class Success(val habitId: Long) : SaveHabitResult
    data class ValidationError(
        val nameError: String? = null,
        val scheduleError: String? = null,
        val targetError: String? = null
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

        val targetError = when (draft.trackingType) {
            HabitTrackingType.STANDARD -> null
            HabitTrackingType.NUMERIC -> {
                when {
                    draft.targetValueScaled == null || draft.targetValueScaled <= 0L ->
                        "Enter a daily target greater than 0."
                    draft.targetUnit.trim().isEmpty() ->
                        "Choose or enter a unit (e.g. ml, pages, steps)."
                    else -> null
                }
            }
            HabitTrackingType.DURATION -> {
                if (draft.targetValueScaled == null || draft.targetValueScaled <= 0L) {
                    "Enter a target duration greater than 0 minutes."
                } else {
                    null
                }
            }
        }

        if (nameError != null || scheduleError != null || targetError != null) {
            return SaveHabitResult.ValidationError(
                nameError = nameError,
                scheduleError = scheduleError,
                targetError = targetError
            )
        }

        val sanitizedDraft = draft.copy(
            name = trimmedName,
            description = draft.description.trim(),
            targetValueScaled = if (draft.trackingType.isMeasurable) draft.targetValueScaled else null,
            targetUnit = when (draft.trackingType) {
                HabitTrackingType.STANDARD -> ""
                HabitTrackingType.DURATION -> "min"
                HabitTrackingType.NUMERIC -> draft.targetUnit.trim()
            },
            targetDescription = if (draft.trackingType.isMeasurable) draft.targetDescription.trim() else ""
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
