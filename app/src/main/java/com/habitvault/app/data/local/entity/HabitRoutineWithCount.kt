package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded

data class HabitRoutineWithCount(
    @Embedded
    val routine: HabitRoutineEntity,
    @ColumnInfo(name = "habit_count")
    val habitCount: Int
)
