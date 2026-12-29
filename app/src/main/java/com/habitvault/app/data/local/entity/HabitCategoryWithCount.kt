package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded

data class HabitCategoryWithCount(
    @Embedded
    val category: HabitCategoryEntity,
    @ColumnInfo(name = "habit_count")
    val habitCount: Int
)
