package com.habitvault.app.data.reminder

import android.content.Context
import java.time.LocalDate

data class PendingSnooze(
    val habitId: Long,
    val triggerAtEpochMillis: Long,
    val reminderDate: LocalDate
)

class ReminderSnoozeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveSnooze(habitId: Long, triggerAtEpochMillis: Long, reminderDate: LocalDate) {
        prefs.edit()
            .putLong(triggerKey(habitId), triggerAtEpochMillis)
            .putLong(dateKey(habitId), reminderDate.toEpochDay())
            .apply()
    }

    fun getSnooze(habitId: Long): PendingSnooze? {
        val trigger = prefs.getLong(triggerKey(habitId), Long.MIN_VALUE)
        val epochDay = prefs.getLong(dateKey(habitId), Long.MIN_VALUE)
        if (trigger == Long.MIN_VALUE || epochDay == Long.MIN_VALUE) return null
        return PendingSnooze(
            habitId = habitId,
            triggerAtEpochMillis = trigger,
            reminderDate = LocalDate.ofEpochDay(epochDay)
        )
    }

    fun getAllSnoozes(): List<PendingSnooze> {
        val habitIds = prefs.all.keys
            .filter { it.startsWith(TRIGGER_KEY_PREFIX) }
            .mapNotNull { it.removePrefix(TRIGGER_KEY_PREFIX).toLongOrNull() }
        return habitIds.mapNotNull { getSnooze(it) }
    }

    fun clear(habitId: Long) {
        prefs.edit()
            .remove(triggerKey(habitId))
            .remove(dateKey(habitId))
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun triggerKey(habitId: Long): String = "$TRIGGER_KEY_PREFIX$habitId"
    private fun dateKey(habitId: Long): String = "$DATE_KEY_PREFIX$habitId"

    companion object {
        private const val PREFS_NAME = "habit_reminder_snooze"
        private const val TRIGGER_KEY_PREFIX = "trigger_ms_"
        private const val DATE_KEY_PREFIX = "date_epoch_"
    }
}
