package com.habitvault.app.data.mapper

import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCategoryWithCount
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitWithCategory
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitCategory
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitCompletionLog
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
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
    createdAtEpochMillis = habit.createdAtEpochMillis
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

fun HabitCompletionLogEntity.toDomain(): HabitCompletionLog = HabitCompletionLog(
    id = id,
    habitId = habitId,
    date = LocalDate.ofEpochDay(dateEpochDay),
    completedAtEpochMillis = completedAtEpochMillis
)
