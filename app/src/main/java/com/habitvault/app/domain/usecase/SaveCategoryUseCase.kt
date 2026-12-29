package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.repository.HabitRepository

sealed interface SaveCategoryResult {
    data class Success(val categoryId: Long) : SaveCategoryResult
    data class ValidationError(val nameError: String) : SaveCategoryResult
}

class SaveCategoryUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(
        draft: HabitCategoryDraft,
        editingCategoryId: Long? = null
    ): SaveCategoryResult {
        val trimmedName = draft.name.trim()
        if (trimmedName.isEmpty()) {
            return SaveCategoryResult.ValidationError("Category name is required.")
        }

        val duplicate = habitRepository.findCategoryByNameIgnoringCase(trimmedName)
        if (duplicate != null && duplicate.id != editingCategoryId) {
            return SaveCategoryResult.ValidationError("A category with that name already exists.")
        }

        val sanitized = draft.copy(name = trimmedName)
        val id = if (editingCategoryId == null) {
            habitRepository.createCategory(sanitized)
        } else {
            habitRepository.updateCategory(editingCategoryId, sanitized)
            editingCategoryId
        }
        return SaveCategoryResult.Success(id)
    }
}
