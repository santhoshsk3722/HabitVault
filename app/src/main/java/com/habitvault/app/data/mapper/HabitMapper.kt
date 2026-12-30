package com.habitvault.app.data.mapper

import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCategoryWithCount
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.data.local.entity.HabitRoutineWithCount
import com.habitvault.app.data.local.entity.HabitWithCategory
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitTrackingType
import java.time.LocalDate
import java.time.LocalTime

fun HabitWithCategory.toDomain(): Habit = Habit(
    id = habit.id,
    name = habit.name,
    description = habit.description,
    categoryId = habit.categoryId,
    categoryName = categoryName,
    icon = HabitIcon.fromKey(habit.iconKey),
    color = HabitColor.fromKey(habit.colorKey),
    frequency = HabitFrequency.fromStorage(
        typeKey = habit.frequencyType,
        weekdaysMask = habit.weekdaysMask,
        weeklyTargetCount = habit.weeklyTargetCount
    ),
    reminderTime = habit.reminderMinutesOfDay?.let { minutes ->
        val safeMinutes = minutes.coerceIn(0, 1439)
        LocalTime.of(safeMinutes / 60, safeMinutes % 60)
    },
    startDate = LocalDate.ofEpochDay(habit.startDateEpochDay),
    isArchived = habit.isArchived,
    createdAtEpochMillis = habit.createdAtEpochMillis,
    routineId = habit.routineId,
    routineName = routineName,
    routineSortOrder = habit.routineSortOrder,
    trackingType = HabitTrackingType.fromKey(habit.trackingType),
    targetValueScaled = habit.targetValueScaled,
    targetUnit = habit.targetUnit,
    targetDescription = habit.targetDescription,
    isDemo = habit.isDemo
)

fun HabitCategoryEntity.toDomain(habitCount: Int = 0): HabitCategory = HabitCategory(
    id = id,
    name = name,
    icon = HabitIcon.fromKey(iconKey),
    colorKey = colorKey,
    sortOrder = sortOrder,
    habitCount = habitCount
)

fun HabitCategoryWithCount.toDomain(): HabitCategory = category.toDomain(habitCount = habitCount)

fun HabitRoutineEntity.toDomain(habitCount: Int = 0): HabitRoutine {
    val safeStart = startTimeMinutes.coerceIn(0, 1439)
    val safeEnd = endTimeMinutes.coerceIn(0, 1439)
    return HabitRoutine(
        id = id,
        name = name,
        description = description,
        icon = HabitIcon.fromKey(iconKey),
        color = HabitColor.fromKey(colorKey),
        sortOrder = sortOrder,
        startTime = LocalTime.of(safeStart / 60, safeStart % 60),
        endTime = LocalTime.of(safeEnd / 60, safeEnd % 60),
        createdAtEpochMillis = createdAtEpochMillis,
        habitCount = habitCount,
        isDemo = isDemo
    )
}

fun HabitRoutineWithCount.toDomain(): HabitRoutine = routine.toDomain(habitCount = habitCount)

fun HabitCompletionLogEntity.toDomain(): HabitCompletionLog = HabitCompletionLog(
    id = id,
    habitId = habitId,
    date = LocalDate.ofEpochDay(dateEpochDay),
    completedAtEpochMillis = completedAtEpochMillis
)

fun HabitProgressEntryEntity.toDomain(): HabitProgressEntry = HabitProgressEntry(
    id = id,
    habitId = habitId,
    date = LocalDate.ofEpochDay(dateEpochDay),
    valueScaled = valueScaled,
    note = note,
    createdAtEpochMillis = createdAtEpochMillis
)
