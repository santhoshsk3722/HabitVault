package com.habitvault.app.data.reminder

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.presentation.widget.HabitVaultWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val app = context.applicationContext as? HabitVaultApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                container.currentDateProvider.refreshNow()
                val today = container.currentDateProvider.currentDate.value
                val activeHabits = container.habitRepository.getActiveHabitsSnapshot()
                val activeIds = activeHabits.mapTo(mutableSetOf()) { it.id }

                container.reminderScheduler.rescheduleAll(activeHabits)

                // Prune orphaned snoozes for deleted/archived habits and restore active snoozes.
                val snoozeStore = ReminderSnoozeStore(context)
                for (pending in snoozeStore.getAllSnoozes()) {
                    if (pending.habitId !in activeIds) {
                        container.reminderScheduler.cancelSnooze(pending.habitId)
                    }
                }
                for (habit in activeHabits) {
                    val completedToday = container.habitRepository.isHabitCompletedOnDate(habit.id, today)
                    container.reminderScheduler.restoreSnoozeIfActive(habit, completedToday)
                }

                if (action in WIDGET_REFRESH_ACTIONS) {
                    val widgetIds = AppWidgetManager.getInstance(context)
                        .getAppWidgetIds(ComponentName(context, HabitVaultWidgetReceiver::class.java))
                    if (widgetIds.isNotEmpty()) {
                        container.widgetUpdater.refreshAllNow()
                        container.widgetUpdater.scheduleMidnightRefresh()
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

        val WIDGET_REFRESH_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED
        )

        val SUPPORTED_ACTIONS: Set<String> = WIDGET_REFRESH_ACTIONS + setOf(
            ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
