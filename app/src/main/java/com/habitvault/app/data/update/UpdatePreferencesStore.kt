package com.habitvault.app.data.update

import android.content.Context
import com.habitvault.app.domain.update.VerificationIntegrityMode

class UpdatePreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    var lastCheckEpochMillis: Long
        get() = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECK_MS, value).apply()

    var dismissedTagName: String?
        get() = prefs.getString(KEY_DISMISSED_TAG, null)
        set(value) = prefs.edit().putString(KEY_DISMISSED_TAG, value).apply()

    var dismissedAtEpochMillis: Long
        get() = prefs.getLong(KEY_DISMISSED_AT_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_DISMISSED_AT_MS, value).apply()

    var lastNotifiedTagName: String?
        get() = prefs.getString(KEY_LAST_NOTIFIED_TAG, null)
        set(value) = prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, value).apply()

    var downloadedApkPath: String?
        get() = prefs.getString(KEY_DOWNLOADED_APK_PATH, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOADED_APK_PATH, value).apply()

    var downloadedTagName: String?
        get() = prefs.getString(KEY_DOWNLOADED_TAG, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOADED_TAG, value).apply()

    var downloadedVersionName: String?
        get() = prefs.getString(KEY_DOWNLOADED_VERSION_NAME, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOADED_VERSION_NAME, value).apply()

    var verificationMode: VerificationIntegrityMode?
        get() = prefs.getString(KEY_VERIFICATION_MODE, null)?.let { name ->
            VerificationIntegrityMode.entries.firstOrNull { it.name == name }
        }
        set(value) = prefs.edit().putString(KEY_VERIFICATION_MODE, value?.name).apply()

    var pendingInstallTagName: String?
        get() = prefs.getString(KEY_PENDING_INSTALL_TAG, null)
        set(value) = prefs.edit().putString(KEY_PENDING_INSTALL_TAG, value).apply()

    var pendingInstallAfterPermission: Boolean
        get() = prefs.getBoolean(KEY_PENDING_INSTALL_PERMISSION, false)
        set(value) = prefs.edit().putBoolean(KEY_PENDING_INSTALL_PERMISSION, value).apply()

    fun clearDownloadedApkInfo() {
        prefs.edit()
            .remove(KEY_DOWNLOADED_APK_PATH)
            .remove(KEY_DOWNLOADED_TAG)
            .remove(KEY_DOWNLOADED_VERSION_NAME)
            .remove(KEY_VERIFICATION_MODE)
            .remove(KEY_PENDING_INSTALL_TAG)
            .remove(KEY_PENDING_INSTALL_PERMISSION)
            .apply()
    }

    fun clearUpdatePromptState() {
        prefs.edit()
            .remove(KEY_DISMISSED_TAG)
            .remove(KEY_DISMISSED_AT_MS)
            .remove(KEY_LAST_NOTIFIED_TAG)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_app_updates"
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
        private const val KEY_DISMISSED_TAG = "dismissed_tag"
        private const val KEY_DISMISSED_AT_MS = "dismissed_at_ms"
        private const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
        private const val KEY_DOWNLOADED_APK_PATH = "downloaded_apk_path"
        private const val KEY_DOWNLOADED_TAG = "downloaded_tag"
        private const val KEY_DOWNLOADED_VERSION_NAME = "downloaded_version_name"
        private const val KEY_VERIFICATION_MODE = "verification_mode"
        private const val KEY_PENDING_INSTALL_TAG = "pending_install_tag"
        private const val KEY_PENDING_INSTALL_PERMISSION = "pending_install_permission"
    }
}
