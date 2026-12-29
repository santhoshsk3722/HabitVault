package com.habitvault.app.data.repository

import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.data.mapper.toDomain
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitCategoryDraft
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.model.HabitTrackingType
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
    private val routineDao = database.habitRoutineDao()
    private val completionLogDao = database.habitCompletionLogDao()
    private val progressEntryDao = database.habitProgressEntryDao()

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
        val resolvedRoutineId = draft.routineId?.takeIf { routineDao.getById(it) != null }
        val nextRoutineOrder = habitDao.getNextRoutineSortOrder(resolvedRoutineId)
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
            startDateEpochDay = draft.startDate.toEpochDay(),
            routineId = resolvedRoutineId,
            routineSortOrder = nextRoutineOrder,
            trackingType = draft.trackingType.key,
            targetValueScaled = if (draft.trackingType.isMeasurable) draft.targetValueScaled else null,
            targetUnit = when (draft.trackingType) {
                HabitTrackingType.STANDARD -> ""
                HabitTrackingType.DURATION -> "min"
                HabitTrackingType.NUMERIC -> draft.targetUnit.trim()
            },
            targetDescription = if (draft.trackingType.isMeasurable) draft.targetDescription.trim() else ""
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
        val resolvedRoutineId = draft.routineId?.takeIf { routineDao.getById(it) != null }
        val resolvedRoutineSortOrder = if (resolvedRoutineId != existing.routineId) {
            habitDao.getNextRoutineSortOrder(resolvedRoutineId)
        } else {
            existing.routineSortOrder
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
            startDateEpochDay = draft.startDate.toEpochDay(),
            routineId = resolvedRoutineId,
            routineSortOrder = resolvedRoutineSortOrder,
            trackingType = draft.trackingType.key,
            targetValueScaled = if (draft.trackingType.isMeasurable) draft.targetValueScaled else null,
            targetUnit = when (draft.trackingType) {
                HabitTrackingType.STANDARD -> ""
                HabitTrackingType.DURATION -> "min"
                HabitTrackingType.NUMERIC -> draft.targetUnit.trim()
            },
            targetDescription = if (draft.trackingType.isMeasurable) draft.targetDescription.trim() else ""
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

    override fun observeRoutines(): Flow<List<HabitRoutine>> =
        routineDao.observeRoutinesWithHabitCount().map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun getRoutineById(routineId: Long): HabitRoutine? {
        val entity = routineDao.getById(routineId) ?: return null
        return entity.toDomain(habitCount = routineDao.countHabitsInRoutine(routineId))
    }

    override suspend fun findRoutineByNameIgnoringCase(name: String): HabitRoutine? =
        routineDao.getByNameIgnoringCase(name.trim())?.toDomain()

    override suspend fun createRoutine(draft: HabitRoutineDraft): Long {
        val id = database.withTransaction {
            val nextOrder = routineDao.getNextSortOrder()
            routineDao.insert(
                HabitRoutineEntity(
                    name = draft.name.trim(),
                    description = draft.description.trim(),
                    iconKey = draft.icon.key,
                    colorKey = draft.color.key,
                    sortOrder = nextOrder,
                    startTimeMinutes = draft.startTime.hour * 60 + draft.startTime.minute,
                    endTimeMinutes = draft.endTime.hour * 60 + draft.endTime.minute,
                    createdAtEpochMillis = nowEpochMillis()
                )
            )
        }
        onDataChanged()
        return id
    }

    override suspend fun updateRoutine(routineId: Long, draft: HabitRoutineDraft) {
        val updated = database.withTransaction {
            val existing = routineDao.getById(routineId) ?: return@withTransaction false
            routineDao.update(
                existing.copy(
                    name = draft.name.trim(),
                    description = draft.description.trim(),
                    iconKey = draft.icon.key,
                    colorKey = draft.color.key,
                    startTimeMinutes = draft.startTime.hour * 60 + draft.startTime.minute,
                    endTimeMinutes = draft.endTime.hour * 60 + draft.endTime.minute
                )
            )
            true
        }
        if (updated) onDataChanged()
    }

    override suspend fun deleteRoutineSafely(routineId: Long): Boolean {
        val deleted = database.withTransaction {
            val existing = routineDao.getById(routineId) ?: return@withTransaction false
            // Explicitly unassign habits before deleting the routine so user habits are always preserved.
            habitDao.unassignAllFromRoutine(existing.id)
            routineDao.deleteById(existing.id) > 0
        }
        if (deleted) onDataChanged()
        return deleted
    }

    override suspend fun reorderRoutines(orderedRoutineIds: List<Long>) {
        var changed = false
        database.withTransaction {
            val all = routineDao.getAllRoutines().associateBy { it.id }
            val updated = mutableListOf<HabitRoutineEntity>()
            var order = 0
            for (id in orderedRoutineIds) {
                val routine = all[id] ?: continue
                if (routine.sortOrder != order) {
                    updated.add(routine.copy(sortOrder = order))
                }
                order++
            }
            for (routine in all.values.filter { it.id !in orderedRoutineIds }) {
                if (routine.sortOrder != order) {
                    updated.add(routine.copy(sortOrder = order))
                }
                order++
            }
            if (updated.isNotEmpty()) {
                routineDao.updateAll(updated)
                changed = true
            }
        }
        if (changed) onDataChanged()
    }

    override suspend fun assignHabitToRoutine(habitId: Long, routineId: Long?) {
        val changed = database.withTransaction {
            val existing = habitDao.getById(habitId) ?: return@withTransaction false
            val validRoutineId = routineId?.takeIf { routineDao.getById(it) != null }
            if (existing.routineId == validRoutineId) return@withTransaction false
            val nextOrder = habitDao.getNextRoutineSortOrder(validRoutineId)
            habitDao.updateRoutineAssignment(habitId, validRoutineId, nextOrder) > 0
        }
        if (changed) onDataChanged()
    }

    override suspend fun reorderHabitsInRoutine(routineId: Long?, orderedHabitIds: List<Long>) {
        var changed = false
        database.withTransaction {
            val groupHabits = habitDao.getActiveHabitsInRoutine(routineId).associateBy { it.id }
            var order = 0
            val seen = mutableSetOf<Long>()
            for (id in orderedHabitIds) {
                val habit = groupHabits[id] ?: continue
                seen.add(id)
                if (habit.routineSortOrder != order) {
                    habitDao.updateRoutineSortOrder(id, order)
                    changed = true
                }
                order++
            }
            for (habit in groupHabits.values.filter { it.id !in seen }) {
                if (habit.routineSortOrder != order) {
                    habitDao.updateRoutineSortOrder(habit.id, order)
                    changed = true
                }
                order++
            }
        }
        if (changed) onDataChanged()
    }

    override suspend fun completeEligibleHabitsInRoutine(
        routineId: Long?,
        date: LocalDate
    ): List<Long> {
        val epochDay = date.toEpochDay()
        val now = nowEpochMillis()
        val newlyCompletedIds = database.withTransaction {
            val habitsInGroup = habitDao.getActiveHabitsInRoutine(routineId)
            val completedIds = mutableListOf<Long>()
            for (entity in habitsInGroup) {
                if (entity.isArchived) continue
                val startDate = LocalDate.ofEpochDay(entity.startDateEpochDay)
                if (date.isBefore(startDate)) continue
                val frequency = HabitFrequency.fromStorage(
                    typeKey = entity.frequencyType,
                    weekdaysMask = entity.weekdaysMask,
                    weeklyTargetCount = entity.weeklyTargetCount
                )
                if (!frequency.isScheduledOn(date)) continue
                val insertedId = completionLogDao.insertIgnoreDuplicate(
                    HabitCompletionLogEntity(
                        habitId = entity.id,
                        dateEpochDay = epochDay,
                        completedAtEpochMillis = now
                    )
                )
                if (insertedId != -1L) {
                    completedIds.add(entity.id)
                }
            }
            completedIds
        }
        if (newlyCompletedIds.isNotEmpty()) {
            onDataChanged()
        }
        return newlyCompletedIds
    }

    override fun observeAllProgressEntries(): Flow<List<HabitProgressEntry>> =
        progressEntryDao.observeAllEntries().map { rows -> rows.map { it.toDomain() } }

    override fun observeProgressEntriesForHabitOnDate(
        habitId: Long,
        date: LocalDate
    ): Flow<List<HabitProgressEntry>> =
        progressEntryDao.observeEntriesForHabitOnDate(habitId, date.toEpochDay())
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun addProgressEntry(
        habitId: Long,
        date: LocalDate,
        valueScaled: Long,
        note: String
    ): Pair<Long, Boolean> {
        if (valueScaled <= 0L) return -1L to false
        val epochDay = date.toEpochDay()
        val outcome = database.withTransaction {
            val habit = habitDao.getById(habitId) ?: return@withTransaction (-1L to false)
            if (habit.isArchived) return@withTransaction (-1L to false)
            val trackingType = HabitTrackingType.fromKey(habit.trackingType)
            if (!trackingType.isMeasurable) return@withTransaction (-1L to false)
            if (date.isBefore(LocalDate.ofEpochDay(habit.startDateEpochDay))) {
                return@withTransaction (-1L to false)
            }

            val entryId = progressEntryDao.insert(
                HabitProgressEntryEntity(
                    habitId = habitId,
                    dateEpochDay = epochDay,
                    valueScaled = valueScaled,
                    note = note.trim(),
                    createdAtEpochMillis = nowEpochMillis()
                )
            )
            val newlyCompleted = syncCompletionLogForTarget(habit, epochDay)
            entryId to newlyCompleted
        }
        if (outcome.first > 0L) onDataChanged()
        return outcome
    }

    override suspend fun updateProgressEntry(
        entryId: Long,
        valueScaled: Long,
        note: String
    ): Boolean {
        if (valueScaled <= 0L) return false
        val updated = database.withTransaction {
            val existing = progressEntryDao.getById(entryId) ?: return@withTransaction false
            val habit = habitDao.getById(existing.habitId) ?: return@withTransaction false
            if (habit.isArchived) return@withTransaction false

            progressEntryDao.update(
                existing.copy(
                    valueScaled = valueScaled,
                    note = note.trim()
                )
            )
            syncCompletionLogForTarget(habit, existing.dateEpochDay)
            true
        }
        if (updated) onDataChanged()
        return updated
    }

    override suspend fun deleteProgressEntry(entryId: Long): Boolean {
        val deleted = database.withTransaction {
            val existing = progressEntryDao.getById(entryId) ?: return@withTransaction false
            val habit = habitDao.getById(existing.habitId)
            if (habit != null && habit.isArchived) return@withTransaction false

            val count = progressEntryDao.deleteById(entryId)
            if (count > 0 && habit != null) {
                syncCompletionLogForTarget(habit, existing.dateEpochDay)
            }
            count > 0
        }
        if (deleted) onDataChanged()
        return deleted
    }

    /**
     * Synchronizes binary [habit_completion_logs] with accumulated progress entries for measurable habits.
     * Returns true if the habit transitioned to completed on [dateEpochDay].
     */
    private suspend fun syncCompletionLogForTarget(
        habit: HabitEntity,
        dateEpochDay: Long
    ): Boolean {
        val target = habit.targetValueScaled ?: return false
        if (target <= 0L) return false
        val total = progressEntryDao.sumScaledValueForDate(habit.id, dateEpochDay)
        return if (total >= target) {
            val inserted = completionLogDao.insertIgnoreDuplicate(
                HabitCompletionLogEntity(
                    habitId = habit.id,
                    dateEpochDay = dateEpochDay,
                    completedAtEpochMillis = nowEpochMillis()
                )
            )
            inserted != -1L
        } else {
            completionLogDao.deleteForHabitAndDate(habit.id, dateEpochDay)
            false
        }
    }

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
