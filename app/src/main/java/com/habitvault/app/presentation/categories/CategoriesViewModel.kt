package com.habitvault.app.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.usecase.DeleteCategoryUseCase
import com.habitvault.app.domain.usecase.ReorderCategoriesUseCase
import com.habitvault.app.domain.usecase.SaveCategoryResult
import com.habitvault.app.domain.usecase.SaveCategoryUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CategoriesViewModel(
    private val habitRepository: HabitRepository,
    private val saveCategoryUseCase: SaveCategoryUseCase,
    private val deleteCategoryUseCase: DeleteCategoryUseCase,
    private val reorderCategoriesUseCase: ReorderCategoriesUseCase
) : ViewModel() {

    private val editorDialogFlow = MutableStateFlow<CategoryEditorDialogState?>(null)
    private val pendingDeleteFlow = MutableStateFlow<HabitCategory?>(null)
    private val feedbackFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<CategoriesUiState> = combine(
        habitRepository.observeCategories(),
        editorDialogFlow,
        pendingDeleteFlow,
        feedbackFlow
    ) { categories, editorDialog, pendingDelete, feedback ->
        CategoriesUiState(
            isLoading = false,
            categories = categories,
            editorDialog = editorDialog,
            categoryPendingDelete = pendingDelete,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(isLoading = true)
    )

    fun openCreateDialog() {
        editorDialogFlow.value = CategoryEditorDialogState()
    }

    fun openEditDialog(category: HabitCategory) {
        editorDialogFlow.value = CategoryEditorDialogState(
            editingCategoryId = category.id,
            name = category.name,
            icon = category.icon,
            color = HabitColor.fromKey(category.colorKey)
        )
    }

    fun dismissEditorDialog() {
        editorDialogFlow.value = null
    }

    fun onDialogNameChange(value: String) {
        editorDialogFlow.update { it?.copy(name = value, nameError = null) }
    }

    fun onDialogIconSelected(icon: HabitIcon) {
        editorDialogFlow.update { it?.copy(icon = icon) }
    }

    fun onDialogColorSelected(color: HabitColor) {
        editorDialogFlow.update { it?.copy(color = color) }
    }

    fun saveCategory() {
        val dialog = editorDialogFlow.value ?: return
        if (dialog.isSaving) return

        editorDialogFlow.update { it?.copy(isSaving = true, nameError = null) }
        viewModelScope.launch {
            val result = saveCategoryUseCase(
                draft = HabitCategoryDraft(
                    name = dialog.name,
                    icon = dialog.icon,
                    color = dialog.color
                ),
                editingCategoryId = dialog.editingCategoryId
            )
            when (result) {
                is SaveCategoryResult.Success -> {
                    editorDialogFlow.value = null
                }
                is SaveCategoryResult.ValidationError -> {
                    editorDialogFlow.update {
                        it?.copy(isSaving = false, nameError = result.nameError)
                    }
                }
            }
        }
    }

    fun moveCategoryUp(categoryId: Long) {
        val current = uiState.value.categories.toMutableList()
        val index = current.indexOfFirst { it.id == categoryId }
        if (index <= 0) return
        val item = current.removeAt(index)
        current.add(index - 1, item)
        viewModelScope.launch {
            reorderCategoriesUseCase(current.map { it.id })
        }
    }

    fun moveCategoryDown(categoryId: Long) {
        val current = uiState.value.categories.toMutableList()
        val index = current.indexOfFirst { it.id == categoryId }
        if (index < 0 || index >= current.lastIndex) return
        val item = current.removeAt(index)
        current.add(index + 1, item)
        viewModelScope.launch {
            reorderCategoriesUseCase(current.map { it.id })
        }
    }

    fun requestDeleteCategory(category: HabitCategory) {
        pendingDeleteFlow.value = category
    }

    fun dismissDeleteDialog() {
        pendingDeleteFlow.value = null
    }

    fun confirmDeleteCategory() {
        val target = pendingDeleteFlow.value ?: return
        pendingDeleteFlow.value = null
        viewModelScope.launch {
            when (val outcome = deleteCategoryUseCase(target.id)) {
                CategoryDeleteOutcome.Deleted -> {
                    feedbackFlow.value = "Deleted \"${target.name}\"."
                }
                is CategoryDeleteOutcome.InUse -> {
                    feedbackFlow.value =
                        "Cannot delete \"${target.name}\" because ${outcome.habitCount} habit(s) use it."
                }
                CategoryDeleteOutcome.LastCategory -> {
                    feedbackFlow.value = "At least one category must remain."
                }
                CategoryDeleteOutcome.NotFound -> Unit
            }
        }
    }

    fun consumeFeedback() {
        feedbackFlow.value = null
    }

    class Factory(
        private val habitRepository: HabitRepository,
        private val saveCategoryUseCase: SaveCategoryUseCase,
        private val deleteCategoryUseCase: DeleteCategoryUseCase,
        private val reorderCategoriesUseCase: ReorderCategoriesUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(CategoriesViewModel::class.java)) {
                return CategoriesViewModel(
                    habitRepository = habitRepository,
                    saveCategoryUseCase = saveCategoryUseCase,
                    deleteCategoryUseCase = deleteCategoryUseCase,
                    reorderCategoriesUseCase = reorderCategoriesUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
