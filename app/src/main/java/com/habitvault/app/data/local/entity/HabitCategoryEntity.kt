package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "habit_categories",
    indices = [
        Index(value = ["name"], unique = true)
    ]
)
data class HabitCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "icon_key", defaultValue = "'star'")
    val iconKey: String = "star",
    @ColumnInfo(name = "color_key")
    val colorKey: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "is_demo", defaultValue = "0")
    val isDemo: Boolean = false
)
