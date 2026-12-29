package com.habitvault.app.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.widget.HabitWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

internal sealed interface ReminderActionOutcome {
    data class Completed(val changed: Boolean) : ReminderActionOutcome
    data object Snoozed : ReminderActionOutcome
    data object RejectedStaleDate : ReminderActionOutcome
    data object RejectedDeleted : ReminderActionOutcome
    data object RejectedArchived : ReminderActionOutcome
    data object RejectedAlreadyCompleted : ReminderActionOutcome
    data object RejectedNoReminder : ReminderActionOutcome
    data object RejectedInvalidInput : ReminderActionOutcome
    data class Failed(val error: Throwable) : ReminderActionOutcome
}

class HabitReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_MARK_COMPLETE && action != ACTION_SNOOZE_10M) return

        val habitId = intent.getLongExtra(AndroidHabitReminderScheduler.EXTRA_HABIT_ID, -1L)
        val reminderEpochDay = intent.getLongExtra(
            AndroidHabitReminderScheduler.EXTRA_REMINDER_EPOCH_DAY,
            Long.MIN_VALUE
        )
        if (habitId <= 0L || reminderEpochDay == Long.MIN_VALUE) return

        val app = context.applicationContext as? HabitVaultApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                executeReminderAction(
                    action = action,
                    habitId = habitId,
                    reminderEpochDay = reminderEpochDay,
                    habitRepository = container.habitRepository,
                    reminderScheduler = container.reminderScheduler,
                    currentDateProvider = container.currentDateProvider,
                    widgetUpdater = container.widgetUpdater,
                    cancelNotification = { id -> HabitNotificationHelper.cancelHabitNotification(context, id) },
                    mutex = actionMutex
                )
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_COMPLETE = "com.habitvault.app.action.REMINDER_MARK_COMPLETE"
        const val ACTION_SNOOZE_10M = "com.habitvault.app.action.REMINDER_SNOOZE_10M"

        private val actionMutex = Mutex()
    }
}

internal suspend fun executeReminderAction(
    action: String,
    habitId: Long,
    reminderEpochDay: Long,
    habitRepository: HabitRepository,
    reminderScheduler: HabitReminderScheduler,
    currentDateProvider: CurrentDateProvider,
    widgetUpdater: HabitWidgetUpdater,
    cancelNotification: (Long) -> Unit,
    mutex: Mutex = Mutex()
): ReminderActionOutcome = mutex.withLock {
    if (habitId <= 0L || reminderEpochDay == Long.MIN_VALUE) {
        return@withLock ReminderActionOutcome.RejectedInvalidInput
    }
    if (action != HabitReminderActionReceiver.ACTION_MARK_COMPLETE &&
        action != HabitReminderActionReceiver.ACTION_SNOOZE_10M
    ) {
        return@withLock ReminderActionOutcome.RejectedInvalidInput
    }

    val reminderDate = try {
        LocalDate.ofEpochDay(reminderEpochDay)
    } catch (e: Exception) {
        cancelNotification(habitId)
        return@withLock ReminderActionOutcome.Failed(e)
    }

    // Refresh date so Dashboard/Analytics also pick up rollover if the app is alive.
    currentDateProvider.refreshNow()
    val today = currentDateProvider.currentDate.value
    if (reminderDate != today) {
        reminderScheduler.cancelSnooze(habitId)
        cancelNotification(habitId)
        return@withLock ReminderActionOutcome.RejectedStaleDate
    }

    return@withLock try {
        val habit = habitRepository.getHabitById(habitId)
        when {
            habit == null -> {
                reminderScheduler.cancelReminder(habitId)
                cancelNotification(habitId)
                ReminderActionOutcome.RejectedDeleted
            }
            habit.isArchived -> {
                reminderScheduler.cancelReminder(habitId)
                cancelNotification(habitId)
                ReminderActionOutcome.RejectedArchived
            }
            action == HabitReminderActionReceiver.ACTION_MARK_COMPLETE -> {
                val changed = habitRepository.setHabitCompletion(
                    habitId = habitId,
                    date = reminderDate,
                    completed = true
                )
                reminderScheduler.cancelSnooze(habitId)
                cancelNotification(habitId)
                if (changed) {
                    // Repository onDataChanged queued a coalesced refresh; await it before finishing broadcast.
                    widgetUpdater.flushPendingRefresh()
                } else {
                    widgetUpdater.refreshAllNow()
                }
                ReminderActionOutcome.Completed(changed = changed)
            }
            else -> {
                val alreadyCompleted = habitRepository.isHabitCompletedOnDate(habitId, reminderDate)
                when {
                    alreadyCompleted -> {
                        reminderScheduler.cancelSnooze(habitId)
                        cancelNotification(habitId)
                        ReminderActionOutcome.RejectedAlreadyCompleted
                    }
                    habit.reminderTime == null -> {
                        reminderScheduler.cancelSnooze(habitId)
                        cancelNotification(habitId)
                        ReminderActionOutcome.RejectedNoReminder
                    }
                    else -> {
                        reminderScheduler.scheduleSnooze(
                            habit = habit,
                            delayMinutes = HabitReminderScheduler.DEFAULT_SNOOZE_MINUTES,
                            reminderDate = reminderDate
                        )
                        cancelNotification(habitId)
                        ReminderActionOutcome.Snoozed
                    }
                }
            }
        }
    } catch (e: Exception) {
        ReminderActionOutcome.Failed(e)
    }
}
