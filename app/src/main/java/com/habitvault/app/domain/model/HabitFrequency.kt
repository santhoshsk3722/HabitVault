package com.habitvault.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class HabitFrequencyType(val key: String) {
    DAILY("DAILY"),
    SELECTED_WEEKDAYS("SELECTED_WEEKDAYS"),
    CUSTOM_WEEKLY("CUSTOM_WEEKLY");

    companion object {
        fun fromKey(key: String): HabitFrequencyType =
            entries.firstOrNull { it.key == key } ?: DAILY
    }
}

data class HabitFrequency(
    val type: HabitFrequencyType = HabitFrequencyType.DAILY,
    val selectedDays: Set<DayOfWeek> = ALL_DAYS,
    val weeklyTargetCount: Int = 7
) {
    fun isScheduledOn(date: LocalDate): Boolean = when (type) {
        HabitFrequencyType.DAILY -> true
        HabitFrequencyType.SELECTED_WEEKDAYS -> date.dayOfWeek in selectedDays
        HabitFrequencyType.CUSTOM_WEEKLY -> true
    }

    fun toWeekdaysMask(): Int {
        var mask = 0
        for (day in selectedDays) {
            mask = mask or (1 shl (day.value - 1))
        }
        return mask
    }

    fun displayLabel(): String = when (type) {
        HabitFrequencyType.DAILY -> "Daily"
        HabitFrequencyType.SELECTED_WEEKDAYS -> {
            if (selectedDays.size == 7) {
                "Every day"
            } else {
                selectedDays
                    .sortedBy { it.value }
                    .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
            }
        }
        HabitFrequencyType.CUSTOM_WEEKLY -> {
            if (weeklyTargetCount == 1) "1x per week" else "${weeklyTargetCount}x per week"
        }
    }

    companion object {
        val ALL_DAYS: Set<DayOfWeek> = DayOfWeek.entries.toSet()
        const val ALL_DAYS_MASK: Int = 127

        fun daysFromMask(mask: Int): Set<DayOfWeek> =
            DayOfWeek.entries.filterTo(mutableSetOf()) { day ->
                (mask and (1 shl (day.value - 1))) != 0
            }

        fun fromStorage(
            typeKey: String,
            weekdaysMask: Int,
            weeklyTargetCount: Int
        ): HabitFrequency {
            val type = HabitFrequencyType.fromKey(typeKey)
            val days = daysFromMask(weekdaysMask).ifEmpty { ALL_DAYS }
            val target = when (type) {
                HabitFrequencyType.DAILY -> 7
                HabitFrequencyType.SELECTED_WEEKDAYS -> days.size.coerceIn(1, 7)
                HabitFrequencyType.CUSTOM_WEEKLY -> weeklyTargetCount.coerceIn(1, 7)
            }
            return HabitFrequency(
                type = type,
                selectedDays = days,
                weeklyTargetCount = target
            )
        }
    }
}
