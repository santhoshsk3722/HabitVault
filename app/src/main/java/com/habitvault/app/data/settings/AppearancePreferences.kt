package com.habitvault.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("SYSTEM", "System"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AnimationIntensity(val key: String, val label: String, val description: String) {
    SUBTLE("SUBTLE", "Subtle", "Minimal movement, quick feedback"),
    BALANCED("BALANCED", "Balanced", "Smooth everyday transitions"),
    EXPRESSIVE("EXPRESSIVE", "Expressive", "Richer springs & micro-interactions");

    companion object {
        fun fromKey(key: String?): AnimationIntensity =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: BALANCED
    }
}

enum class TransitionSpeed(val key: String, val label: String, val durationMultiplier: Float) {
    FAST("FAST", "Fast", 0.65f),
    NORMAL("NORMAL", "Normal", 1.0f),
    RELAXED("RELAXED", "Relaxed", 1.35f);

    companion object {
        fun fromKey(key: String?): TransitionSpeed =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NORMAL
    }
}

data class AppearancePreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val animationsEnabled: Boolean = true,
    val intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val speed: TransitionSpeed = TransitionSpeed.NORMAL,
    val hapticsEnabled: Boolean = true,
    val celebrationsEnabled: Boolean = true
) {
    fun summaryLabel(): String {
        val motion = if (!animationsEnabled) "Motion Off" else "${intensity.label} • ${speed.label}"
        return "${themeMode.label} • $motion"
    }
}

/**
 * SharedPreferences-backed store for UI appearance and motion preferences.
 * Avoids unnecessary Room migrations for pure UI settings and exposes a live [StateFlow].
 */
class AppearancePreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _preferences = MutableStateFlow(read())
    val preferences: StateFlow<AppearancePreferences> = _preferences.asStateFlow()

    fun read(): AppearancePreferences = AppearancePreferences(
        themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null)),
        animationsEnabled = prefs.getBoolean(KEY_ANIMATIONS_ENABLED, true),
        intensity = AnimationIntensity.fromKey(prefs.getString(KEY_INTENSITY, null)),
        speed = TransitionSpeed.fromKey(prefs.getString(KEY_SPEED, null)),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
        celebrationsEnabled = prefs.getBoolean(KEY_CELEBRATIONS_ENABLED, true)
    )

    fun save(updated: AppearancePreferences) {
        prefs.edit()
            .putString(KEY_THEME_MODE, updated.themeMode.key)
            .putBoolean(KEY_ANIMATIONS_ENABLED, updated.animationsEnabled)
            .putString(KEY_INTENSITY, updated.intensity.key)
            .putString(KEY_SPEED, updated.speed.key)
            .putBoolean(KEY_HAPTICS_ENABLED, updated.hapticsEnabled)
            .putBoolean(KEY_CELEBRATIONS_ENABLED, updated.celebrationsEnabled)
            .apply()
        _preferences.value = updated
    }

    fun update(transform: (AppearancePreferences) -> AppearancePreferences) {
        save(transform(_preferences.value))
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
        _preferences.value = AppearancePreferences()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_appearance_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ANIMATIONS_ENABLED = "animations_enabled"
        private const val KEY_INTENSITY = "animation_intensity"
        private const val KEY_SPEED = "transition_speed"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_CELEBRATIONS_ENABLED = "celebrations_enabled"
    }
}
