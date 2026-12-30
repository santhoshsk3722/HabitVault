package com.habitvault.app.data.settings

import android.content.Context
import java.time.LocalDate

enum class DailyMood(val label: String) {
    ENERGIZED("Energized"),
    FOCUSED("Focused"),
    CALM("Calm"),
    TIRED("Tired")
}

data class DailyReflection(
    val date: LocalDate,
    val mood: DailyMood?,
    val note: String
)

/**
 * Lightweight local store for daily mood & 1-line reflection notes.
 * Preserves Room schema v9 without requiring a database migration.
 */
class DailyReflectionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(date: LocalDate): DailyReflection {
        val key = date.toString()
        val moodName = prefs.getString("${KEY_MOOD_PREFIX}$key", null)
        val mood = moodName?.let { name -> DailyMood.entries.firstOrNull { it.name == name } }
        val note = prefs.getString("${KEY_NOTE_PREFIX}$key", "").orEmpty()
        return DailyReflection(date = date, mood = mood, note = note)
    }

    fun save(date: LocalDate, mood: DailyMood?, note: String) {
        val key = date.toString()
        prefs.edit()
            .putString("${KEY_MOOD_PREFIX}$key", mood?.name)
            .putString("${KEY_NOTE_PREFIX}$key", note.trim())
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_daily_reflection"
        private const val KEY_MOOD_PREFIX = "mood_"
        private const val KEY_NOTE_PREFIX = "note_"
    }
}
