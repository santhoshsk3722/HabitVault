package com.habitvault.app.domain.model

data class HabitCategory(
    val id: Long,
    val name: String,
    val icon: HabitIcon = HabitIcon.STAR,
    val colorKey: String,
    val sortOrder: Int,
    val habitCount: Int = 0
)
