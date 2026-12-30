package com.habitvault.app.data.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.habitvault.app.MainActivity
import com.habitvault.app.R
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.domain.update.GitHubRelease

object UpdateNotificationHelper {
    const val CHANNEL_ID = "app_updates"
    const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    private const val NOTIFICATION_ID = 70_001
    private const val PROGRESS_NOTIFICATION_ID = 70_002

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.update_notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    private fun openSettingsPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SETTINGS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showUpdateAvailableNotification(context: Context, release: GitHubRelease): Boolean {
        ensureChannel(context)
        if (!HabitNotificationHelper.hasNotificationPermission(context)) return false

        val versionLabel = if (release.tagName.startsWith("v", ignoreCase = true)) {
            release.tagName
        } else {
            "v${release.tagName}"
        }
        val title = context.getString(R.string.update_notification_title)
        val body = context.getString(R.string.update_notification_body, versionLabel)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openSettingsPendingIntent(context, NOTIFICATION_ID))
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showDownloadProgressNotification(context: Context, tagName: String, percent: Int): Boolean {
        ensureChannel(context)
        if (!HabitNotificationHelper.hasNotificationPermission(context)) return false

        val clamped = percent.coerceIn(0, 100)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(context.getString(R.string.update_downloading_notification_title, tagName))
            .setContentText("$clamped%")
            .setProgress(100, clamped, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openSettingsPendingIntent(context, PROGRESS_NOTIFICATION_ID))
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showUpdateReadyToInstallNotification(context: Context, tagName: String): Boolean {
        cancelProgressNotification(context)
        ensureChannel(context)
        if (!HabitNotificationHelper.hasNotificationPermission(context)) return false

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(context.getString(R.string.update_ready_notification_title, tagName))
            .setContentText(context.getString(R.string.update_ready_notification_body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openSettingsPendingIntent(context, NOTIFICATION_ID))
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelProgressNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
    }

    fun cancelUpdateNotification(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID)
        manager.cancel(PROGRESS_NOTIFICATION_ID)
    }
}
