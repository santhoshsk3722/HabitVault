package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository

class DeleteHabitUseCase(
    private val habitRepository: HabitRepository,
    private val reminderScheduler: HabitReminderScheduler? = null
) {
    suspend operator fun invoke(habitId: Long) {
        reminderScheduler?.cancelReminder(habitId)
        habitRepository.deleteHabit(habitId)
    }
}
