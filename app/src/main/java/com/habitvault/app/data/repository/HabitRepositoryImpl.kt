package com.habitvault.app.data.repository

import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.mapper.toDomain
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.repository.CategoryDeleteOutcome
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class HabitRepositoryImpl(
    private val database: HabitVaultDatabase,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
    private val onDataChanged: () -> Unit = {}
) : HabitRepository {

    private val habitDao = database.habitDao()
    private val categoryDao = database.habitCategoryDao()
    private val completionLogDao = database.habitCompletionLogDao()

    override fun observeActiveHabits(): Flow<List<Habit>> =
        habitDao.observeActiveHabitsWithCategory().map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeAllHabits(): Flow<List<Habit>> =
        habitDao.observeAllHabitsWithCategory().map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeHabitById(habitId: Long): Flow<Habit?> =
        habitDao.observeHabitWithCategoryById(habitId).map { row ->
            row?.toDomain()
        }

    override fun observeCategories(): Flow<List<HabitCategory>> =
        categoryDao.observeCategoriesWithHabitCount().map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeAllCompletionLogs(): Flow<List<HabitCompletionLog>> =
        completionLogDao.observeAllLogs().map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun getActiveHabitsSnapshot(): List<Habit> =
        observeActiveHabits().first()

    override suspend fun getHabitById(habitId: Long): Habit? =
        habitDao.observeHabitWithCategoryById(habitId).first()?.toDomain()

    override suspend fun isHabitCompletedOnDate(habitId: Long, date: LocalDate): Boolean =
        completionLogDao.exists(habitId, date.toEpochDay())

    override suspend fun createHabit(draft: HabitDraft): Long {
        val resolvedCategoryId = if (categoryDao.getById(draft.categoryId) != null) {
            draft.categoryId
        } else {
            categoryDao.getAllCategories().firstOrNull()?.id ?: HabitVaultDatabase.DEFAULT_CATEGORY_ID
        }
        val entity = HabitEntity(
            name = draft.name.trim(),
            description = draft.description.trim(),
            isArchived = false,
            createdAtEpochMillis = nowEpochMillis(),
            categoryId = resolvedCategoryId,
            iconKey = draft.icon.key,
            colorKey = draft.color.key,
            frequencyType = draft.frequency.type.key,
            weekdaysMask = when (draft.frequency.type) {
                HabitFrequencyType.DAILY -> 127
                HabitFrequencyType.SELECTED_WEEKDAYS -> draft.frequency.toWeekdaysMask()
                HabitFrequencyType.CUSTOM_WEEKLY -> 127
            },
            weeklyTargetCount = when (draft.frequency.type) {
                HabitFrequencyType.DAILY -> 7
                HabitFrequencyType.SELECTED_WEEKDAYS -> draft.frequency.selectedDays.size.coerceIn(1, 7)
                HabitFrequencyType.CUSTOM_WEEKLY -> draft.frequency.weeklyTargetCount.coerceIn(1, 7)
            },
            reminderMinutesOfDay = draft.reminderTime?.let { it.hour * 60 + it.minute },
            startDateEpochDay = draft.startDate.toEpochDay()
        )
        val id = habitDao.insert(entity)
        onDataChanged()
        return id
    }

    override suspend fun updateHabit(habitId: Long, draft: HabitDraft) {
        val existing = habitDao.getById(habitId) ?: return
        val resolvedCategoryId = if (categoryDao.getById(draft.categoryId) != null) {
            draft.categoryId
        } else {
            existing.categoryId
        }
        val updated = existing.copy(
            name = draft.name.trim(),
            description = draft.description.trim(),
            categoryId = resolvedCategoryId,
            iconKey = draft.icon.key,
            colorKey = draft.color.key,
            frequencyType = draft.frequency.type.key,
            weekdaysMask = when (draft.frequency.type) {
                HabitFrequencyType.DAILY -> 127
                HabitFrequencyType.SELECTED_WEEKDAYS -> draft.frequency.toWeekdaysMask()
                HabitFrequencyType.CUSTOM_WEEKLY -> 127
            },
            weeklyTargetCount = when (draft.frequency.type) {
                HabitFrequencyType.DAILY -> 7
                HabitFrequencyType.SELECTED_WEEKDAYS -> draft.frequency.selectedDays.size.coerceIn(1, 7)
                HabitFrequencyType.CUSTOM_WEEKLY -> draft.frequency.weeklyTargetCount.coerceIn(1, 7)
            },
            reminderMinutesOfDay = draft.reminderTime?.let { it.hour * 60 + it.minute },
            startDateEpochDay = draft.startDate.toEpochDay()
        )
        habitDao.update(updated)
        onDataChanged()
    }

    override suspend fun setHabitArchived(habitId: Long, archived: Boolean) {
        habitDao.setArchived(habitId, archived)
        onDataChanged()
    }

    override suspend fun deleteHabit(habitId: Long) {
        habitDao.deleteById(habitId)
        onDataChanged()
    }

    override suspend fun createCategory(draft: HabitCategoryDraft): Long =
        database.withTransaction {
            val nextOrder = categoryDao.getNextSortOrder()
            categoryDao.insert(
                HabitCategoryEntity(
                    name = draft.name.trim(),
                    iconKey = draft.icon.key,
                    colorKey = draft.color.key,
                    sortOrder = nextOrder
                )
            )
        }

    override suspend fun updateCategory(categoryId: Long, draft: HabitCategoryDraft) {
        val existing = categoryDao.getById(categoryId) ?: return
        categoryDao.update(
            existing.copy(
                name = draft.name.trim(),
                iconKey = draft.icon.key,
                colorKey = draft.color.key
            )
        )
        onDataChanged()
    }

    override suspend fun reorderCategories(orderedCategoryIds: List<Long>) {
        database.withTransaction {
            val all = categoryDao.getAllCategories().associateBy { it.id }
            val updated = mutableListOf<HabitCategoryEntity>()
            var order = 0
            for (id in orderedCategoryIds) {
                val category = all[id] ?: continue
                if (category.sortOrder != order) {
                    updated.add(category.copy(sortOrder = order))
                }
                order++
            }
            // Append any categories not present in orderedCategoryIds so none are dropped.
            for (category in all.values.filter { it.id !in orderedCategoryIds }) {
                if (category.sortOrder != order) {
                    updated.add(category.copy(sortOrder = order))
                }
                order++
            }
            if (updated.isNotEmpty()) {
                categoryDao.updateAll(updated)
            }
        }
    }

    override suspend fun deleteCategoryIfUnused(categoryId: Long): CategoryDeleteOutcome =
        database.withTransaction {
            val existing = categoryDao.getById(categoryId) ?: return@withTransaction CategoryDeleteOutcome.NotFound
            val totalCategories = categoryDao.countCategories()
            if (totalCategories <= 1) {
                return@withTransaction CategoryDeleteOutcome.LastCategory
            }
            val referencingHabits = categoryDao.countHabitsUsingCategory(existing.id)
            if (referencingHabits > 0) {
                return@withTransaction CategoryDeleteOutcome.InUse(referencingHabits)
            }
            categoryDao.deleteById(existing.id)
            CategoryDeleteOutcome.Deleted
        }

    override suspend fun findCategoryByNameIgnoringCase(name: String): HabitCategory? =
        categoryDao.getByNameIgnoringCase(name.trim())?.toDomain()

    override suspend fun setHabitCompletion(
        habitId: Long,
        date: LocalDate,
        completed: Boolean
    ): Boolean {
        val epochDay = date.toEpochDay()
        val changed = if (completed) {
            val insertedRowId = completionLogDao.insertIgnoreDuplicate(
                HabitCompletionLogEntity(
                    habitId = habitId,
                    dateEpochDay = epochDay,
                    completedAtEpochMillis = nowEpochMillis()
                )
            )
            insertedRowId != -1L
        } else {
            completionLogDao.deleteForHabitAndDate(habitId, epochDay) > 0
        }
        if (changed) {
            onDataChanged()
        }
        return changed
    }

    override suspend fun toggleHabitCompletion(habitId: Long, date: LocalDate): Boolean {
        val newCompletedState = database.withTransaction {
            val epochDay = date.toEpochDay()
            if (completionLogDao.exists(habitId, epochDay)) {
                completionLogDao.deleteForHabitAndDate(habitId, epochDay)
                false
            } else {
                completionLogDao.insertIgnoreDuplicate(
                    HabitCompletionLogEntity(
                        habitId = habitId,
                        dateEpochDay = epochDay,
                        completedAtEpochMillis = nowEpochMillis()
                    )
                )
                true
            }
        }
        onDataChanged()
        return newCompletedState
    }
}
