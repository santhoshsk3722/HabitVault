package com.habitvault.app.domain.reminder

import com.habitvault.app.domain.model.Habit

interface HabitReminderScheduler {
    fun scheduleReminder(habit: Habit)
    fun cancelReminder(habitId: Long)
    fun rescheduleAll(habits: List<Habit>)
}
