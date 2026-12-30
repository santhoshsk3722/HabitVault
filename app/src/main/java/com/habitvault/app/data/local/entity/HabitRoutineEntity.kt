package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "habit_routines",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["sort_order"])
    ]
)
data class HabitRoutineEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "icon_key")
    val iconKey: String,
    @ColumnInfo(name = "color_key")
    val colorKey: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "start_time_minutes")
    val startTimeMinutes: Int,
    @ColumnInfo(name = "end_time_minutes")
    val endTimeMinutes: Int,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0")
    val isDemo: Boolean = false
)
