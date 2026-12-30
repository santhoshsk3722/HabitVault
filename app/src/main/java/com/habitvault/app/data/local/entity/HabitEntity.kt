package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "habits",
    foreignKeys = [
        ForeignKey(
            entity = HabitCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION
        ),
        ForeignKey(
            entity = HabitRoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routine_id"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.NO_ACTION
        )
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["is_archived"]),
        Index(value = ["routine_id"])
    ]
)
data class HabitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    @ColumnInfo(name = "icon_key")
    val iconKey: String,
    @ColumnInfo(name = "color_key")
    val colorKey: String,
    @ColumnInfo(name = "frequency_type")
    val frequencyType: String,
    @ColumnInfo(name = "weekdays_mask")
    val weekdaysMask: Int,
    @ColumnInfo(name = "weekly_target_count")
    val weeklyTargetCount: Int,
    @ColumnInfo(name = "reminder_minutes_of_day")
    val reminderMinutesOfDay: Int?,
    @ColumnInfo(name = "start_date_epoch_day")
    val startDateEpochDay: Long,
    @ColumnInfo(name = "routine_id")
    val routineId: Long? = null,
    @ColumnInfo(name = "routine_sort_order", defaultValue = "0")
    val routineSortOrder: Int = 0,
    @ColumnInfo(name = "tracking_type", defaultValue = "'STANDARD'")
    val trackingType: String = "STANDARD",
    @ColumnInfo(name = "target_value_scaled")
    val targetValueScaled: Long? = null,
    @ColumnInfo(name = "target_unit", defaultValue = "''")
    val targetUnit: String = "",
    @ColumnInfo(name = "target_description", defaultValue = "''")
    val targetDescription: String = "",
    @ColumnInfo(name = "is_demo", defaultValue = "0")
    val isDemo: Boolean = false
)
