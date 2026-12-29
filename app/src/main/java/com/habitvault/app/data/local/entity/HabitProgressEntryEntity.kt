package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "habit_progress_entries",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.NO_ACTION
        )
    ],
    indices = [
        Index(value = ["habit_id"]),
        Index(value = ["habit_id", "date_epoch_day"])
    ]
)
data class HabitProgressEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "habit_id")
    val habitId: Long,
    @ColumnInfo(name = "date_epoch_day")
    val dateEpochDay: Long,
    /**
     * Scaled integer avoiding floating-point precision errors:
     * - For NUMERIC habits: value * 1_000 (3 decimal places, e.g. ₹500.50 -> 500_500L).
     * - For DURATION habits: exact whole seconds (e.g. 25 min -> 1_500L).
     */
    @ColumnInfo(name = "value_scaled")
    val valueScaled: Long,
    val note: String = "",
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long
)
