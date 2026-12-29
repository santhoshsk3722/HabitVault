package com.habitvault.app.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.domain.logic.ReminderScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

class HabitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidHabitReminderScheduler.ACTION_HABIT_REMINDER) return
        val habitId = intent.getLongExtra(AndroidHabitReminderScheduler.EXTRA_HABIT_ID, -1L)
        if (habitId <= 0L) return

        val app = context.applicationContext as? HabitVaultApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                val habit = container.habitRepository.getHabitById(habitId)
                if (habit == null || habit.isArchived || habit.reminderTime == null) {
                    container.reminderScheduler.cancelReminder(habitId)
                    return@launch
                }

                val now = ZonedDateTime.now()
                val today = now.toLocalDate()
                val dedupStore = ReminderDeduplicationStore(context)
                val completedToday = container.habitRepository.isHabitCompletedOnDate(habitId, today)

                if (ReminderScheduleCalculator.shouldNotifyNow(habit, completedToday, now) &&
                    !dedupStore.hasSentForDate(habitId, today)
                ) {
                    if (HabitNotificationHelper.showHabitReminder(context, habit)) {
                        dedupStore.markSentForDate(habitId, today)
                    }
                }

                // Always chain the next valid occurrence after the current instant.
                val nextScheduler = AndroidHabitReminderScheduler(
                    context = context,
                    nowProvider = { now.plusSeconds(1) }
                )
                nextScheduler.scheduleReminder(habit)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
