package com.habitvault.app.data.detection

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.habitvault.app.MainActivity
import com.habitvault.app.R
import com.habitvault.app.domain.finance.MoneyFormatter

object DetectionPermissionsHelper {
    const val EXTRA_OPEN_MONEY_PENDING = "extra_open_money_pending"

    fun hasSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED

    fun hasNotificationAccess(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val flat = ComponentName(context, NotificationTransactionDetector::class.java).flattenToString()
        val flatShort = ComponentName(context, NotificationTransactionDetector::class.java).flattenToShortString()
        return enabledListeners.split(':').any { it.equals(flat, ignoreCase = true) || it.equals(flatShort, ignoreCase = true) }
    }

    fun createNotificationAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}

object DetectionNotificationHelper {
    const val CHANNEL_ID = "transaction_detection_v1"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Detected transactions",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Privacy-safe alerts when a possible transaction needs your confirmation."
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyCandidateReady(
        context: Context,
        pendingId: Long,
        amountMinor: Long,
        currencyCode: String,
        merchant: String,
        sourceApp: String
    ) {
        ensureChannel(context)
        if (!com.habitvault.app.data.reminder.HabitNotificationHelper.hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DetectionPermissionsHelper.EXTRA_OPEN_MONEY_PENDING, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            70_000 + (pendingId.toInt() and 0x0FFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val formatted = MoneyFormatter.format(amountMinor, currencyCode)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_money)
            .setContentTitle("Review detected transaction ($formatted)")
            .setContentText("$merchant • $sourceApp • Tap to confirm or ignore")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(
                70_000 + (pendingId.toInt() and 0x0FFF),
                notification
            )
        } catch (_: SecurityException) {
            // Permission revoked between check and notify; safe to ignore.
        }
    }
}
