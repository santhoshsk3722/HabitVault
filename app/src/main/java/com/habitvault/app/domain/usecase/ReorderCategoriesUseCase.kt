package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.repository.HabitRepository

class ReorderCategoriesUseCase(
    private val habitRepository: HabitRepository
) {
    suspend operator fun invoke(orderedCategoryIds: List<Long>) {
        habitRepository.reorderCategories(orderedCategoryIds)
    }
}
