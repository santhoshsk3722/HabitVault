package com.habitvault.app.data.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.habitvault.app.MainActivity
import com.habitvault.app.R
import com.habitvault.app.domain.model.Habit
import java.time.LocalDate

object HabitNotificationHelper {
    // New channel ID so devices that already created `habit_reminders` (IMPORTANCE_DEFAULT)
    // receive IMPORTANCE_HIGH heads-up support without deleting the old channel.
    const val CHANNEL_ID = "habit_reminders_v2"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_description)
            enableVibration(true)
            setSound(Settings.System.DEFAULT_NOTIFICATION_URI, audioAttributes)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildReminderNotification(
        context: Context,
        habit: Habit,
        reminderDate: LocalDate = LocalDate.now()
    ): Notification {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(habit.id),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markCompleteIntent = Intent(context, HabitReminderActionReceiver::class.java).apply {
            action = HabitReminderActionReceiver.ACTION_MARK_COMPLETE
            putExtra(AndroidHabitReminderScheduler.EXTRA_HABIT_ID, habit.id)
            putExtra(AndroidHabitReminderScheduler.EXTRA_REMINDER_EPOCH_DAY, reminderDate.toEpochDay())
        }
        val markCompletePendingIntent = PendingIntent.getBroadcast(
            context,
            markCompleteRequestCodeFor(habit.id),
            markCompleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, HabitReminderActionReceiver::class.java).apply {
            action = HabitReminderActionReceiver.ACTION_SNOOZE_10M
            putExtra(AndroidHabitReminderScheduler.EXTRA_HABIT_ID, habit.id)
            putExtra(AndroidHabitReminderScheduler.EXTRA_REMINDER_EPOCH_DAY, reminderDate.toEpochDay())
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeActionRequestCodeFor(habit.id),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = habit.description.ifBlank {
            context.getString(R.string.notification_habit_default_body, habit.categoryName)
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(habit.name)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(
                R.drawable.ic_habit_check,
                context.getString(R.string.notification_action_mark_complete),
                markCompletePendingIntent
            )
            .addAction(
                R.drawable.ic_notifications,
                context.getString(R.string.notification_action_snooze_10m),
                snoozePendingIntent
            )
            .build()
    }

    fun showHabitReminder(
        context: Context,
        habit: Habit,
        reminderDate: LocalDate = LocalDate.now()
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val notification = buildReminderNotification(context, habit, reminderDate)
        return try {
            NotificationManagerCompat.from(context).notify(notificationIdFor(habit.id), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelHabitNotification(context: Context, habitId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(habitId))
    }

    fun notificationIdFor(habitId: Long): Int =
        10_000 + ((habitId xor (habitId ushr 32)).toInt() and 0x0FFF_FFFF)

    fun markCompleteRequestCodeFor(habitId: Long): Int =
        50_000 + ((habitId xor (habitId ushr 32)).toInt() and 0x0FFF_FFFF)

    fun snoozeActionRequestCodeFor(habitId: Long): Int =
        60_000 + ((habitId xor (habitId ushr 32)).toInt() and 0x0FFF_FFFF)
}
