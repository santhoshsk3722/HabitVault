package com.habitvault.app.data.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ExactAlarmAndNotificationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun sampleHabit(
        id: Long = 10L,
        name: String = "Morning run",
        description: String = "5 km easy pace",
        reminderTime: LocalTime? = LocalTime.of(7, 0)
    ): Habit = Habit(
        id = id,
        name = name,
        description = description,
        categoryId = 2L,
        categoryName = "Health",
        icon = HabitIcon.FLAME,
        color = HabitColor.CORAL,
        frequency = HabitFrequency(),
        reminderTime = reminderTime,
        startDate = LocalDate.of(2026, 12, 1),
        isArchived = false,
        createdAtEpochMillis = 0L
    )

    @Test
    fun manifestDeclaresExactAlarmAndExistingPermissionsAndBroadcastActions() {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val permissions = packageInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in permissions)
        assertTrue(Manifest.permission.RECEIVE_BOOT_COMPLETED in permissions)
        assertTrue(Manifest.permission.SCHEDULE_EXACT_ALARM in permissions)

        assertTrue(Intent.ACTION_BOOT_COMPLETED in ReminderRescheduleReceiver.SUPPORTED_ACTIONS)
        assertTrue(Intent.ACTION_MY_PACKAGE_REPLACED in ReminderRescheduleReceiver.SUPPORTED_ACTIONS)
        assertTrue(Intent.ACTION_TIMEZONE_CHANGED in ReminderRescheduleReceiver.SUPPORTED_ACTIONS)
        assertTrue(Intent.ACTION_TIME_CHANGED in ReminderRescheduleReceiver.SUPPORTED_ACTIONS)
        assertTrue(
            ReminderRescheduleReceiver.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED in
                ReminderRescheduleReceiver.SUPPORTED_ACTIONS
        )
    }

    @Test
    fun exactAlarmSettingsIntentTargetsAppPackage() {
        val intent = AndroidHabitReminderScheduler.createExactAlarmSettingsIntent(context)
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent.action)
        assertEquals("package:${context.packageName}", intent.data?.toString())
    }

    @Test
    fun schedulerUsesExactWhenAllowedAndFallsBackToInexactWhenDenied() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        val fixedNow = ZonedDateTime.of(2026, 12, 29, 6, 0, 0, 0, ZoneId.of("UTC"))
        val scheduler = AndroidHabitReminderScheduler(context, nowProvider = { fixedNow })
        val habit = sampleHabit()

        // Exact alarm denied -> falls back to inexact allowWhileIdle alarm.
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse(scheduler.canScheduleExactAlarms())
        scheduler.scheduleReminder(habit)
        val inexactAlarm = shadowAlarmManager.scheduledAlarms.lastOrNull()
        assertNotNull(inexactAlarm)
        assertTrue(inexactAlarm!!.isAllowWhileIdle)
        assertTrue(inexactAlarm.windowLengthMs != ShadowAlarmManager.WINDOW_EXACT)

        // Exact alarm allowed -> schedules exact allowWhileIdle alarm.
        scheduler.cancelReminder(habit.id)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(scheduler.canScheduleExactAlarms())
        scheduler.scheduleReminder(habit)
        val exactAlarm = shadowAlarmManager.scheduledAlarms.lastOrNull()
        assertNotNull(exactAlarm)
        assertTrue(exactAlarm!!.isAllowWhileIdle)
        assertEquals(ShadowAlarmManager.WINDOW_EXACT, exactAlarm.windowLengthMs)
    }

    @Test
    fun notificationChannelIsHighImportanceAndPreservesLegacyChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Simulate a device that previously created the legacy channel.
        val legacyChannel = NotificationChannel(
            "habit_reminders",
            "Old reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(legacyChannel)

        HabitNotificationHelper.ensureChannel(context)

        assertEquals("habit_reminders_v2", HabitNotificationHelper.CHANNEL_ID)
        val newChannel = manager.getNotificationChannel(HabitNotificationHelper.CHANNEL_ID)
        assertNotNull(newChannel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, newChannel!!.importance)
        assertTrue(newChannel.shouldVibrate())
        assertEquals(Settings.System.DEFAULT_NOTIFICATION_URI, newChannel.sound)

        // Legacy channel must remain untouched.
        val preservedLegacy = manager.getNotificationChannel("habit_reminders")
        assertNotNull(preservedLegacy)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, preservedLegacy!!.importance)
    }

    @Test
    fun reminderNotificationUsesHighPriorityHeadsUpSettingsAndContent() {
        val habit = sampleHabit(name = "Read 20 pages", description = "Before bed")
        val notification = HabitNotificationHelper.buildReminderNotification(context, habit)

        assertEquals(HabitNotificationHelper.CHANNEL_ID, notification.channelId)
        assertEquals(Notification.CATEGORY_REMINDER, notification.category)
        @Suppress("DEPRECATION")
        assertEquals(NotificationCompat.PRIORITY_HIGH, notification.priority)
        assertTrue((notification.flags and Notification.FLAG_AUTO_CANCEL) != 0)
        // On API 26+, sound and vibration are governed by the notification channel
        // (verified in notificationChannelIsHighImportanceAndPreservesLegacyChannel).
        assertNotNull(notification.contentIntent)
        assertEquals("Read 20 pages", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Before bed", notification.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun exactAlarmPromptStoreRecordsPromptOnce() {
        val store = ExactAlarmPromptStore(context)
        assertFalse(store.hasPrompted())
        store.markPrompted()
        assertTrue(store.hasPrompted())
    }
}
