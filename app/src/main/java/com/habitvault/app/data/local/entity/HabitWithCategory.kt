package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded

data class HabitWithCategory(
    @Embedded
    val habit: HabitEntity,
    @ColumnInfo(name = "category_name")
    val categoryName: String,
    @ColumnInfo(name = "routine_name")
    val routineName: String? = null
)
