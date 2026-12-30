package com.habitvault.app.data.detection

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.domain.detection.SUPPORTED_PAYMENT_APPS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads notifications ONLY from user-allowed payment/bank apps when Notification Access is
 * explicitly granted and detection is enabled. Ignores ongoing, summary, self, and OS-redacted
 * notifications. Never logs or uploads raw notification content.
 */
class NotificationTransactionDetector : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val supportedLabels = SUPPORTED_PAYMENT_APPS.associate { it.packageName to it.displayName }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return
        if (pkg == packageName) return
        val notification = posted.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val app = applicationContext as? HabitVaultApplication ?: return
        val prefs = app.container.detectionPreferencesStore.read()
        if (!prefs.isNotificationActive || pkg !in prefs.enabledNotificationPackages) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { plainText }
        if (title.isBlank() && body.isBlank()) return

        val displayName = supportedLabels[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        val postedAt = posted.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        serviceScope.launch {
            app.container.pendingTransactionManager.processIncomingNotification(
                packageName = pkg,
                appDisplayName = displayName,
                title = title,
                text = body,
                timestampMillis = postedAt,
                isRealAndroidEvent = true
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
