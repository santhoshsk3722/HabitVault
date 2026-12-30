package com.habitvault.app.domain.model

import java.time.LocalDate
import java.time.LocalTime

data class Habit(
    val id: Long,
    val name: String,
    val description: String,
    val categoryId: Long,
    val categoryName: String,
    val icon: HabitIcon,
    val color: HabitColor,
    val frequency: HabitFrequency,
    val reminderTime: LocalTime?,
    val startDate: LocalDate,
    val isArchived: Boolean,
    val createdAtEpochMillis: Long,
    val routineId: Long? = null,
    val routineName: String? = null,
    val routineSortOrder: Int = 0,
    val trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
    val targetValueScaled: Long? = null,
    val targetUnit: String = "",
    val targetDescription: String = "",
    val isDemo: Boolean = false
)
