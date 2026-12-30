package com.habitvault.app.data.ai

import android.content.Context
import com.habitvault.app.domain.ai.AiCoachingStyle
import com.habitvault.app.domain.ai.AiDifficulty
import com.habitvault.app.domain.ai.AiFocusArea
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiSuggestionFrequency

class AiPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(): AiPreferences = AiPreferences(
        localInsightsEnabled = prefs.getBoolean(KEY_LOCAL_INSIGHTS_ENABLED, true),
        cloudAiEnabled = prefs.getBoolean(KEY_CLOUD_AI_ENABLED, false),
        allowDetailedHabitSharing = prefs.getBoolean(KEY_ALLOW_DETAILED_SHARING, false),
        coachingStyle = AiCoachingStyle.fromKey(prefs.getString(KEY_COACHING_STYLE, null)),
        mainFocus = AiFocusArea.fromKey(prefs.getString(KEY_MAIN_FOCUS, null)),
        difficulty = AiDifficulty.fromKey(prefs.getString(KEY_DIFFICULTY, null)),
        dailyAvailableMinutes = prefs.getInt(KEY_DAILY_MINUTES, 60).coerceIn(10, 480),
        suggestionFrequency = AiSuggestionFrequency.fromKey(prefs.getString(KEY_SUGGESTION_FREQ, null)),
        endpointUrl = prefs.getString(KEY_ENDPOINT_URL, null)
            ?.takeIf { it.isNotBlank() } ?: AiPreferences.DEFAULT_ENDPOINT_URL,
        modelName = prefs.getString(KEY_MODEL_NAME, null)
            ?.takeIf { it.isNotBlank() } ?: AiPreferences.DEFAULT_MODEL_NAME
    )

    fun save(preferences: AiPreferences) {
        prefs.edit()
            .putBoolean(KEY_LOCAL_INSIGHTS_ENABLED, preferences.localInsightsEnabled)
            .putBoolean(KEY_CLOUD_AI_ENABLED, preferences.cloudAiEnabled)
            .putBoolean(KEY_ALLOW_DETAILED_SHARING, preferences.allowDetailedHabitSharing)
            .putString(KEY_COACHING_STYLE, preferences.coachingStyle.key)
            .putString(KEY_MAIN_FOCUS, preferences.mainFocus.key)
            .putString(KEY_DIFFICULTY, preferences.difficulty.key)
            .putInt(KEY_DAILY_MINUTES, preferences.dailyAvailableMinutes.coerceIn(10, 480))
            .putString(KEY_SUGGESTION_FREQ, preferences.suggestionFrequency.key)
            .putString(KEY_ENDPOINT_URL, preferences.endpointUrl.trim())
            .putString(KEY_MODEL_NAME, preferences.modelName.trim())
            .apply()
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_ai_preferences"
        private const val KEY_LOCAL_INSIGHTS_ENABLED = "local_insights_enabled"
        private const val KEY_CLOUD_AI_ENABLED = "cloud_ai_enabled"
        private const val KEY_ALLOW_DETAILED_SHARING = "allow_detailed_sharing"
        private const val KEY_COACHING_STYLE = "coaching_style"
        private const val KEY_MAIN_FOCUS = "main_focus"
        private const val KEY_DIFFICULTY = "difficulty"
        private const val KEY_DAILY_MINUTES = "daily_available_minutes"
        private const val KEY_SUGGESTION_FREQ = "suggestion_frequency"
        private const val KEY_ENDPOINT_URL = "endpoint_url"
        private const val KEY_MODEL_NAME = "model_name"
    }
}
