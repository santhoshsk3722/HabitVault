package com.habitvault.app.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.habitvault.app.domain.logic.ReminderScheduleCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import java.time.LocalDate
import java.time.ZonedDateTime

class AndroidHabitReminderScheduler(
    private val context: Context,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() }
) : HabitReminderScheduler {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val dedupStore = ReminderDeduplicationStore(context)
    private val snoozeStore = ReminderSnoozeStore(context)

    override fun canScheduleExactAlarms(): Boolean = canScheduleExactAlarms(context)

    override fun scheduleReminder(habit: Habit) {
        if (habit.isDemo) {
            cancelReminder(habit.id)
            return
        }
        val triggerAtMillis = ReminderScheduleCalculator.computeNextTriggerMillis(
            habit = habit,
            now = nowProvider()
        )
        if (triggerAtMillis == null) {
            cancelReminder(habit.id)
            return
        }

        val pendingIntent = buildPendingIntent(habit.id, createIfMissing = true) ?: return
        scheduleAlarmAt(pendingIntent, triggerAtMillis)
    }

    override fun cancelReminder(habitId: Long) {
        val pendingIntent = buildPendingIntent(habitId, createIfMissing = false)
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        cancelSnooze(habitId)
        dedupStore.clear(habitId)
    }

    override fun rescheduleAll(habits: List<Habit>) {
        habits.forEach { habit ->
            if (!habit.isDemo && !habit.isArchived && habit.reminderTime != null) {
                scheduleReminder(habit)
            } else {
                cancelReminder(habit.id)
            }
        }
    }

    override fun scheduleSnooze(
        habit: Habit,
        delayMinutes: Long,
        reminderDate: LocalDate?
    ) {
        if (habit.isArchived || habit.reminderTime == null || delayMinutes <= 0L) {
            cancelSnooze(habit.id)
            return
        }
        val now = nowProvider()
        val effectiveDate = reminderDate ?: now.toLocalDate()
        if (effectiveDate != now.toLocalDate()) {
            cancelSnooze(habit.id)
            return
        }
        val triggerAtMillis = now.toInstant().toEpochMilli() + (delayMinutes * 60_000L)
        scheduleSnoozeAt(habit.id, triggerAtMillis, effectiveDate)
    }

    override fun cancelSnooze(habitId: Long) {
        val pendingIntent = buildSnoozePendingIntent(
            habitId = habitId,
            reminderEpochDay = null,
            createIfMissing = false
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        snoozeStore.clear(habitId)
    }

    override fun restoreSnoozeIfActive(habit: Habit, isCompletedToday: Boolean) {
        val pending = snoozeStore.getSnooze(habit.id) ?: return
        val now = nowProvider()
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()

        val stillValid = !habit.isArchived &&
            habit.reminderTime != null &&
            !isCompletedToday &&
            pending.reminderDate == today &&
            pending.triggerAtEpochMillis > nowMillis

        if (!stillValid) {
            cancelSnooze(habit.id)
            return
        }

        scheduleSnoozeAt(habit.id, pending.triggerAtEpochMillis, pending.reminderDate)
    }

    private fun scheduleSnoozeAt(
        habitId: Long,
        triggerAtMillis: Long,
        reminderDate: LocalDate
    ) {
        val pendingIntent = buildSnoozePendingIntent(
            habitId = habitId,
            reminderEpochDay = reminderDate.toEpochDay(),
            createIfMissing = true
        ) ?: return
        scheduleAlarmAt(pendingIntent, triggerAtMillis)
        snoozeStore.saveSnooze(habitId, triggerAtMillis, reminderDate)
    }

    private fun scheduleAlarmAt(pendingIntent: PendingIntent, triggerAtMillis: Long) {
        // Cancel any previous alarm for this PendingIntent so duplicates never accumulate.
        alarmManager.cancel(pendingIntent)

        val canUseExact = canScheduleExactAlarms()
        try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildPendingIntent(habitId: Long, createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(context, HabitReminderReceiver::class.java).apply {
            action = ACTION_HABIT_REMINDER
            putExtra(EXTRA_HABIT_ID, habitId)
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(habitId),
            intent,
            flags
        )
    }

    private fun buildSnoozePendingIntent(
        habitId: Long,
        reminderEpochDay: Long?,
        createIfMissing: Boolean
    ): PendingIntent? {
        val intent = Intent(context, HabitReminderReceiver::class.java).apply {
            action = ACTION_HABIT_REMINDER_SNOOZE
            putExtra(EXTRA_HABIT_ID, habitId)
            if (reminderEpochDay != null) {
                putExtra(EXTRA_REMINDER_EPOCH_DAY, reminderEpochDay)
            }
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            context,
            snoozeRequestCodeFor(habitId),
            intent,
            flags
        )
    }

    companion object {
        const val ACTION_HABIT_REMINDER = "com.habitvault.app.action.HABIT_REMINDER"
        const val ACTION_HABIT_REMINDER_SNOOZE = "com.habitvault.app.action.HABIT_REMINDER_SNOOZE"
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_REMINDER_EPOCH_DAY = "extra_reminder_epoch_day"

        fun canScheduleExactAlarms(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            return manager.canScheduleExactAlarms()
        }

        fun createExactAlarmSettingsIntent(context: Context): Intent =
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }

        fun requestCodeFor(habitId: Long): Int =
            20_000 + ((habitId xor (habitId ushr 32)).toInt() and 0x0FFF_FFFF)

        fun snoozeRequestCodeFor(habitId: Long): Int =
            40_000 + ((habitId xor (habitId ushr 32)).toInt() and 0x0FFF_FFFF)
    }
}
