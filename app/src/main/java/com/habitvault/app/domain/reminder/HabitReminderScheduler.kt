package com.habitvault.app.domain.reminder

import com.habitvault.app.domain.model.Habit

interface HabitReminderScheduler {
    fun canScheduleExactAlarms(): Boolean = true
    fun scheduleReminder(habit: Habit)
    fun cancelReminder(habitId: Long)
    fun rescheduleAll(habits: List<Habit>)
}
