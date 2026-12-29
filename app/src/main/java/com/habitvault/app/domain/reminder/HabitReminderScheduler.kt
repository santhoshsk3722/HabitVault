package com.habitvault.app.domain.reminder

import com.habitvault.app.domain.model.Habit
import java.time.LocalDate

interface HabitReminderScheduler {
    fun canScheduleExactAlarms(): Boolean = true
    fun scheduleReminder(habit: Habit)
    fun cancelReminder(habitId: Long)
    fun rescheduleAll(habits: List<Habit>)
    fun scheduleSnooze(
        habit: Habit,
        delayMinutes: Long = DEFAULT_SNOOZE_MINUTES,
        reminderDate: LocalDate? = null
    ) = Unit
    fun cancelSnooze(habitId: Long) = Unit
    fun restoreSnoozeIfActive(habit: Habit, isCompletedToday: Boolean) = Unit

    companion object {
        const val DEFAULT_SNOOZE_MINUTES: Long = 10L
    }
}
