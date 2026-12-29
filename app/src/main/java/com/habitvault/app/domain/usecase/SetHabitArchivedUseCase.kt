package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository

class SetHabitArchivedUseCase(
    private val habitRepository: HabitRepository,
    private val reminderScheduler: HabitReminderScheduler? = null
) {
    suspend operator fun invoke(habitId: Long, archived: Boolean) {
        habitRepository.setHabitArchived(habitId, archived)
        reminderScheduler?.let { scheduler ->
            if (archived) {
                scheduler.cancelReminder(habitId)
            } else {
                val habit = habitRepository.getHabitById(habitId)
                if (habit != null && !habit.isArchived && habit.reminderTime != null) {
                    scheduler.scheduleReminder(habit)
                }
            }
        }
    }
}
