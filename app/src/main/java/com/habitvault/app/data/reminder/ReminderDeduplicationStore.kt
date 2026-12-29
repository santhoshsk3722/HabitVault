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

    fun getHabitIdsSentForDate(date: LocalDate): Set<Long> {
        val targetEpochDay = date.toEpochDay()
        val result = mutableSetOf<Long>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_PREFIX) && value is Long && value == targetEpochDay) {
                key.removePrefix(KEY_PREFIX).toLongOrNull()?.let(result::add)
            }
        }
        return result
    }

    fun replaceAllForDate(date: LocalDate, habitIds: Set<Long>) {
        val editor = prefs.edit().clear()
        val epochDay = date.toEpochDay()
        for (habitId in habitIds) {
            editor.putLong(keyFor(habitId), epochDay)
        }
        editor.apply()
    }

    fun clear(habitId: Long) {
        prefs.edit().remove(keyFor(habitId)).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun keyFor(habitId: Long): String = "$KEY_PREFIX$habitId"

    companion object {
        private const val PREFS_NAME = "habit_reminder_dedup"
        private const val KEY_PREFIX = "last_sent_"
    }
}
