package com.habitvault.app.domain.model

import java.time.LocalTime

data class HabitRoutine(
    val id: Long,
    val name: String,
    val description: String,
    val icon: HabitIcon,
    val color: HabitColor,
    val sortOrder: Int,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val createdAtEpochMillis: Long,
    val habitCount: Int = 0,
    val isDemo: Boolean = false
) {
    val startMinutesOfDay: Int get() = startTime.hour * 60 + startTime.minute
    val endMinutesOfDay: Int get() = endTime.hour * 60 + endTime.minute

    val crossesMidnight: Boolean get() = endMinutesOfDay < startMinutesOfDay

    /**
     * Returns true if [time] falls within `[startTime, endTime)`.
     * Supports windows crossing midnight (e.g. `22:00` to `02:00`).
     */
    fun containsTime(time: LocalTime): Boolean {
        val minute = time.hour * 60 + time.minute
        return if (!crossesMidnight) {
            minute in startMinutesOfDay until endMinutesOfDay
        } else {
            minute >= startMinutesOfDay || minute < endMinutesOfDay
        }
    }

    /**
     * Minutes strictly ahead from [now] until this routine's next start time (1..1440).
     */
    fun minutesUntilStart(now: LocalTime): Int {
        val nowMinute = now.hour * 60 + now.minute
        val diff = startMinutesOfDay - nowMinute
        return if (diff > 0) diff else diff + 1_440
    }
}

data class HabitRoutineDraft(
    val name: String,
    val description: String = "",
    val icon: HabitIcon = HabitIcon.STAR,
    val color: HabitColor = HabitColor.TEAL,
    val startTime: LocalTime = LocalTime.of(6, 0),
    val endTime: LocalTime = LocalTime.of(9, 0)
)

data class RoutineTemplate(
    val key: String,
    val name: String,
    val description: String,
    val icon: HabitIcon,
    val color: HabitColor,
    val startTime: LocalTime,
    val endTime: LocalTime
) {
    fun toDraft(): HabitRoutineDraft = HabitRoutineDraft(
        name = name,
        description = description,
        icon = icon,
        color = color,
        startTime = startTime,
        endTime = endTime
    )

    companion object {
        val BUILT_IN_TEMPLATES: List<RoutineTemplate> = listOf(
            RoutineTemplate(
                key = "morning_productivity",
                name = "Morning Productivity",
                description = "Start the day focused and organized.",
                icon = HabitIcon.FLAME,
                color = HabitColor.AMBER,
                startTime = LocalTime.of(6, 0),
                endTime = LocalTime.of(9, 0)
            ),
            RoutineTemplate(
                key = "study_routine",
                name = "Study Routine",
                description = "Dedicated deep learning and practice block.",
                icon = HabitIcon.BOOK,
                color = HabitColor.BLUE,
                startTime = LocalTime.of(9, 30),
                endTime = LocalTime.of(12, 0)
            ),
            RoutineTemplate(
                key = "fitness_routine",
                name = "Fitness Routine",
                description = "Exercise, mobility, and recovery habits.",
                icon = HabitIcon.BOLT,
                color = HabitColor.CORAL,
                startTime = LocalTime.of(17, 0),
                endTime = LocalTime.of(18, 30)
            ),
            RoutineTemplate(
                key = "evening_wind_down",
                name = "Evening Wind-down",
                description = "Unplug, reflect, and prepare for restful sleep.",
                icon = HabitIcon.MOON,
                color = HabitColor.INDIGO,
                startTime = LocalTime.of(21, 0),
                endTime = LocalTime.of(22, 30)
            ),
            RoutineTemplate(
                key = "weekend_routine",
                name = "Weekend Routine",
                description = "Reset, recharge, and plan the week ahead.",
                icon = HabitIcon.STAR,
                color = HabitColor.TEAL,
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(12, 0)
            )
        )
    }
}
