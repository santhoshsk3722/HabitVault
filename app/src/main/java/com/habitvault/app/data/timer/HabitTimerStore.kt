package com.habitvault.app.data.timer

import android.content.Context
import java.time.LocalDate

data class ActiveTimerSnapshot(
    val habitId: Long,
    val date: LocalDate,
    val accumulatedSeconds: Long,
    val runningSinceEpochMillis: Long?,
    val isRunning: Boolean
) {
    fun elapsedSecondsAt(nowEpochMillis: Long): Long {
        if (!isRunning || runningSinceEpochMillis == null) return accumulatedSeconds.coerceAtLeast(0L)
        val deltaSeconds = ((nowEpochMillis - runningSinceEpochMillis) / 1_000L).coerceAtLeast(0L)
        return (accumulatedSeconds + deltaSeconds).coerceAtLeast(0L)
    }
}

/**
 * Lightweight SharedPreferences-backed timer state store.
 * Survives app backgrounding, configuration changes, and process death without a foreground service.
 */
class HabitTimerStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(): ActiveTimerSnapshot? {
        val habitId = prefs.getLong(KEY_HABIT_ID, -1L)
        val epochDay = prefs.getLong(KEY_DATE_EPOCH_DAY, Long.MIN_VALUE)
        if (habitId <= 0L || epochDay == Long.MIN_VALUE) return null
        val accumulated = prefs.getLong(KEY_ACCUMULATED_SECONDS, 0L).coerceAtLeast(0L)
        val isRunning = prefs.getBoolean(KEY_IS_RUNNING, false)
        val runningSince = prefs.getLong(KEY_RUNNING_SINCE_MS, -1L).takeIf { it > 0L && isRunning }
        return ActiveTimerSnapshot(
            habitId = habitId,
            date = LocalDate.ofEpochDay(epochDay),
            accumulatedSeconds = accumulated,
            runningSinceEpochMillis = runningSince,
            isRunning = isRunning
        )
    }

    fun startOrResume(habitId: Long, date: LocalDate, nowEpochMillis: Long = System.currentTimeMillis()): ActiveTimerSnapshot {
        val existing = read()
        val baseAccumulated = if (existing != null && existing.habitId == habitId && existing.date == date) {
            if (existing.isRunning) existing.elapsedSecondsAt(nowEpochMillis) else existing.accumulatedSeconds
        } else {
            0L
        }
        prefs.edit()
            .putLong(KEY_HABIT_ID, habitId)
            .putLong(KEY_DATE_EPOCH_DAY, date.toEpochDay())
            .putLong(KEY_ACCUMULATED_SECONDS, baseAccumulated)
            .putLong(KEY_RUNNING_SINCE_MS, nowEpochMillis)
            .putBoolean(KEY_IS_RUNNING, true)
            .apply()
        return ActiveTimerSnapshot(
            habitId = habitId,
            date = date,
            accumulatedSeconds = baseAccumulated,
            runningSinceEpochMillis = nowEpochMillis,
            isRunning = true
        )
    }

    fun pause(nowEpochMillis: Long = System.currentTimeMillis()): ActiveTimerSnapshot? {
        val existing = read() ?: return null
        val elapsed = existing.elapsedSecondsAt(nowEpochMillis)
        prefs.edit()
            .putLong(KEY_ACCUMULATED_SECONDS, elapsed)
            .remove(KEY_RUNNING_SINCE_MS)
            .putBoolean(KEY_IS_RUNNING, false)
            .apply()
        return existing.copy(
            accumulatedSeconds = elapsed,
            runningSinceEpochMillis = null,
            isRunning = false
        )
    }

    fun stopAndClear(nowEpochMillis: Long = System.currentTimeMillis()): ActiveTimerSnapshot? {
        val existing = read() ?: return null
        val elapsed = existing.elapsedSecondsAt(nowEpochMillis)
        clear()
        return existing.copy(
            accumulatedSeconds = elapsed,
            runningSinceEpochMillis = null,
            isRunning = false
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_duration_timer"
        private const val KEY_HABIT_ID = "habit_id"
        private const val KEY_DATE_EPOCH_DAY = "date_epoch_day"
        private const val KEY_ACCUMULATED_SECONDS = "accumulated_seconds"
        private const val KEY_RUNNING_SINCE_MS = "running_since_ms"
        private const val KEY_IS_RUNNING = "is_running"
    }
}
