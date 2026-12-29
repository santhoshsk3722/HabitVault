package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.repository.HabitRepository

sealed interface SaveRoutineResult {
    data class Success(val routineId: Long) : SaveRoutineResult
    data class ValidationError(
        val nameError: String? = null,
        val timeError: String? = null
    ) : SaveRoutineResult
}

class SaveRoutineUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(
        draft: HabitRoutineDraft,
        editingRoutineId: Long? = null
    ): SaveRoutineResult {
        val trimmedName = draft.name.trim()
        val nameError = when {
            trimmedName.isEmpty() -> "Routine name is required."
            else -> {
                val existing = habitRepository.findRoutineByNameIgnoringCase(trimmedName)
                if (existing != null && existing.id != editingRoutineId) {
                    "A routine named '$trimmedName' already exists."
                } else {
                    null
                }
            }
        }

        val timeError = if (draft.startTime == draft.endTime) {
            "Start and end time must be different."
        } else {
            null
        }

        if (nameError != null || timeError != null) {
            return SaveRoutineResult.ValidationError(
                nameError = nameError,
                timeError = timeError
            )
        }

        val sanitized = draft.copy(
            name = trimmedName,
            description = draft.description.trim()
        )
        val id = if (editingRoutineId == null) {
            habitRepository.createRoutine(sanitized)
        } else {
            habitRepository.updateRoutine(editingRoutineId, sanitized)
            editingRoutineId
        }
        return SaveRoutineResult.Success(id)
    }
}
