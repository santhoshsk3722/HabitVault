package com.habitvault.app.data.ai

import android.content.Context

/**
 * Lightweight SharedPreferences store for dismissed weekly recommendation IDs.
 * Avoids unnecessary Room schema migrations for transient UI dismissal state.
 */
class WeeklyReviewDismissalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDismissedIds(): Set<String> = prefs.getStringSet(KEY_DISMISSED, emptySet()).orEmpty().toSet()

    fun dismiss(id: String) {
        val updated = getDismissedIds().toMutableSet().apply { add(id) }
        // Keep bounded to avoid unbounded growth over years of usage.
        val bounded = if (updated.size > MAX_DISMISSED) updated.toList().takeLast(MAX_DISMISSED).toSet() else updated
        prefs.edit().putStringSet(KEY_DISMISSED, bounded).apply()
    }

    fun clearAll() {
        prefs.edit().remove(KEY_DISMISSED).apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_weekly_review_ui"
        private const val KEY_DISMISSED = "dismissed_recommendation_ids"
        private const val MAX_DISMISSED = 200
    }
}
