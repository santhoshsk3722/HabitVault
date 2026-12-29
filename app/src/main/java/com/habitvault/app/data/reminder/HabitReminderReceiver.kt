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
import java.time.LocalDate
import java.time.ZonedDateTime

class HabitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != AndroidHabitReminderScheduler.ACTION_HABIT_REMINDER &&
            action != AndroidHabitReminderScheduler.ACTION_HABIT_REMINDER_SNOOZE
        ) {
            return
        }

        val habitId = intent.getLongExtra(AndroidHabitReminderScheduler.EXTRA_HABIT_ID, -1L)
        if (habitId <= 0L) return

        val app = context.applicationContext as? HabitVaultApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                val isSnooze = action == AndroidHabitReminderScheduler.ACTION_HABIT_REMINDER_SNOOZE
                val now = ZonedDateTime.now()
                val today = now.toLocalDate()

                if (isSnooze) {
                    container.reminderScheduler.cancelSnooze(habitId)
                }

                val habit = container.habitRepository.getHabitById(habitId)
                if (habit == null || habit.isArchived || habit.reminderTime == null) {
                    container.reminderScheduler.cancelReminder(habitId)
                    HabitNotificationHelper.cancelHabitNotification(context, habitId)
                    return@launch
                }

                val completedToday = container.habitRepository.isHabitCompletedOnDate(habitId, today)
                if (isSnooze) {
                    val epochDay = intent.getLongExtra(
                        AndroidHabitReminderScheduler.EXTRA_REMINDER_EPOCH_DAY,
                        Long.MIN_VALUE
                    )
                    if (epochDay == Long.MIN_VALUE || LocalDate.ofEpochDay(epochDay) != today) {
                        HabitNotificationHelper.cancelHabitNotification(context, habitId)
                        return@launch
                    }
                    if (ReminderScheduleCalculator.shouldNotifyNow(habit, completedToday, now)) {
                        HabitNotificationHelper.showHabitReminder(context, habit, reminderDate = today)
                    } else if (completedToday) {
                        HabitNotificationHelper.cancelHabitNotification(context, habitId)
                    }
                    // Preserve the normal scheduled recurring reminder untouched.
                    return@launch
                }

                val dedupStore = ReminderDeduplicationStore(context)
                if (completedToday) {
                    HabitNotificationHelper.cancelHabitNotification(context, habitId)
                } else if (ReminderScheduleCalculator.shouldNotifyNow(habit, completedToday, now) &&
                    !dedupStore.hasSentForDate(habitId, today)
                ) {
                    if (HabitNotificationHelper.showHabitReminder(context, habit, reminderDate = today)) {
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
                pendingResult?.finish()
            }
        }
    }
}
