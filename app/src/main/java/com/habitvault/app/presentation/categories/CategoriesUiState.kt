package com.habitvault.app.presentation.categories

import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon

data class CategoryEditorDialogState(
    val editingCategoryId: Long? = null,
    val name: String = "",
    val icon: HabitIcon = HabitIcon.STAR,
    val color: HabitColor = HabitColor.TEAL,
    val nameError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditMode: Boolean
        get() = editingCategoryId != null
}

data class CategoriesUiState(
    val isLoading: Boolean = true,
    val categories: List<HabitCategory> = emptyList(),
    val editorDialog: CategoryEditorDialogState? = null,
    val categoryPendingDelete: HabitCategory? = null,
    val feedbackMessage: String? = null
)
