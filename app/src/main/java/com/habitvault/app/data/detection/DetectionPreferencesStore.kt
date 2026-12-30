package com.habitvault.app.data.detection

import android.content.Context
import com.habitvault.app.domain.detection.SUPPORTED_PAYMENT_APPS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DetectionPreferences(
    val smsDetectionEnabled: Boolean = false,
    val notificationDetectionEnabled: Boolean = false,
    val isPaused: Boolean = false,
    val enabledNotificationPackages: Set<String> = SUPPORTED_PAYMENT_APPS.map { it.packageName }.toSet(),
    val notifyOnDetection: Boolean = true,
    /** Real Android event timestamps only — NEVER updated by Test Lab simulations. */
    val lastRealSmsEventEpochMillis: Long? = null,
    val lastRealNotificationEventEpochMillis: Long? = null,
    val lastRealParsedEpochMillis: Long? = null
) {
    val isSmsActive: Boolean get() = smsDetectionEnabled && !isPaused
    val isNotificationActive: Boolean get() = notificationDetectionEnabled && !isPaused
}

class DetectionPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _preferences = MutableStateFlow(read())
    val preferences: StateFlow<DetectionPreferences> = _preferences.asStateFlow()

    fun read(): DetectionPreferences {
        val defaultPackages = SUPPORTED_PAYMENT_APPS.map { it.packageName }.toSet()
        val storedPackages = prefs.getStringSet(KEY_ENABLED_PACKAGES, null)
        return DetectionPreferences(
            smsDetectionEnabled = prefs.getBoolean(KEY_SMS_ENABLED, false),
            notificationDetectionEnabled = prefs.getBoolean(KEY_NOTIFICATION_ENABLED, false),
            isPaused = prefs.getBoolean(KEY_PAUSED, false),
            enabledNotificationPackages = storedPackages?.toSet() ?: defaultPackages,
            notifyOnDetection = prefs.getBoolean(KEY_NOTIFY_ON_DETECTION, true),
            lastRealSmsEventEpochMillis = prefs.getLong(KEY_LAST_REAL_SMS, 0L).takeIf { it > 0L },
            lastRealNotificationEventEpochMillis = prefs.getLong(KEY_LAST_REAL_NOTIF, 0L).takeIf { it > 0L },
            lastRealParsedEpochMillis = prefs.getLong(KEY_LAST_REAL_PARSED, 0L).takeIf { it > 0L }
        )
    }

    fun save(updated: DetectionPreferences) {
        prefs.edit()
            .putBoolean(KEY_SMS_ENABLED, updated.smsDetectionEnabled)
            .putBoolean(KEY_NOTIFICATION_ENABLED, updated.notificationDetectionEnabled)
            .putBoolean(KEY_PAUSED, updated.isPaused)
            .putStringSet(KEY_ENABLED_PACKAGES, updated.enabledNotificationPackages)
            .putBoolean(KEY_NOTIFY_ON_DETECTION, updated.notifyOnDetection)
            .putLong(KEY_LAST_REAL_SMS, updated.lastRealSmsEventEpochMillis ?: 0L)
            .putLong(KEY_LAST_REAL_NOTIF, updated.lastRealNotificationEventEpochMillis ?: 0L)
            .putLong(KEY_LAST_REAL_PARSED, updated.lastRealParsedEpochMillis ?: 0L)
            .apply()
        _preferences.value = updated
    }

    fun recordRealSmsEvent(timestampMillis: Long, parsed: Boolean) {
        update {
            it.copy(
                lastRealSmsEventEpochMillis = timestampMillis,
                lastRealParsedEpochMillis = if (parsed) timestampMillis else it.lastRealParsedEpochMillis
            )
        }
    }

    fun recordRealNotificationEvent(timestampMillis: Long, parsed: Boolean) {
        update {
            it.copy(
                lastRealNotificationEventEpochMillis = timestampMillis,
                lastRealParsedEpochMillis = if (parsed) timestampMillis else it.lastRealParsedEpochMillis
            )
        }
    }

    fun update(transform: (DetectionPreferences) -> DetectionPreferences) {
        save(transform(read()))
    }

    companion object {
        private const val PREFS_NAME = "habitvault_detection_preferences"
        private const val KEY_SMS_ENABLED = "sms_detection_enabled"
        private const val KEY_NOTIFICATION_ENABLED = "notification_detection_enabled"
        private const val KEY_PAUSED = "detection_paused"
        private const val KEY_ENABLED_PACKAGES = "enabled_notification_packages"
        private const val KEY_NOTIFY_ON_DETECTION = "notify_on_detection"
        private const val KEY_LAST_REAL_SMS = "last_real_sms_event_ms"
        private const val KEY_LAST_REAL_NOTIF = "last_real_notif_event_ms"
        private const val KEY_LAST_REAL_PARSED = "last_real_parsed_event_ms"
    }
}
