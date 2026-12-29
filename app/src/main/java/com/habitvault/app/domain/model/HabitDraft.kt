package com.habitvault.app.domain.model

import java.time.LocalDate
import java.time.LocalTime

data class HabitDraft(
    val name: String,
    val description: String,
    val categoryId: Long,
    val icon: HabitIcon,
    val color: HabitColor,
    val frequency: HabitFrequency,
    val reminderTime: LocalTime?,
    val startDate: LocalDate,
    val routineId: Long? = null,
    val trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
    val targetValueScaled: Long? = null,
    val targetUnit: String = "",
    val targetDescription: String = ""
)
