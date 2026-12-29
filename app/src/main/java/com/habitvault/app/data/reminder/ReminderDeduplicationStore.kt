package com.habitvault.app.data.reminder

import android.content.Context
import java.time.LocalDate

class ReminderDeduplicationStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun hasSentForDate(habitId: Long, date: LocalDate): Boolean =
        prefs.getLong(keyFor(habitId), Long.MIN_VALUE) == date.toEpochDay()

    fun markSentForDate(habitId: Long, date: LocalDate) {
        prefs.edit().putLong(keyFor(habitId), date.toEpochDay()).apply()
    }

    fun clear(habitId: Long) {
        prefs.edit().remove(keyFor(habitId)).apply()
    }

    private fun keyFor(habitId: Long): String = "last_sent_$habitId"

    companion object {
        private const val PREFS_NAME = "habit_reminder_dedup"
    }
}
