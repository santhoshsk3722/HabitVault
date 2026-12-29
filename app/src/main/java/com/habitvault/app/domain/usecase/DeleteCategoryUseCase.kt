package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.repository.HabitRepository

class DeleteCategoryUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(categoryId: Long): CategoryDeleteOutcome =
        habitRepository.deleteCategoryIfUnused(categoryId)
}
