package com.habitvault.app.data.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.habitvault.app.domain.widget.HabitWidgetUpdater
import com.habitvault.app.presentation.widget.HabitVaultWidget
import com.habitvault.app.presentation.widget.HabitWidgetMidnightReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicBoolean

class GlanceHabitWidgetUpdater(
    private val context: Context,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val refreshAction: (suspend () -> Unit)? = null
) : HabitWidgetUpdater {

    private val appContext = context.applicationContext
    private val refreshMutex = Mutex()
    private val refreshQueued = AtomicBoolean(false)

    override fun requestRefresh() {
        refreshQueued.set(true)
        scope.launch {
            drainRefreshIfIdle()
        }
    }

    override suspend fun refreshAllNow() {
        refreshQueued.set(true)
        drainRefreshWaiting()
    }

    override suspend fun flushPendingRefresh() {
        // Wait for any in-flight refresh to finish and run once if a refresh is still queued.
        drainRefreshWaiting()
    }

    private suspend fun drainRefreshIfIdle() {
        if (!refreshMutex.tryLock()) {
            // An active refresh will observe refreshQueued before releasing the lock.
            return
        }
        try {
            runQueuedRefreshesLocked()
        } finally {
            refreshMutex.unlock()
        }
        if (refreshQueued.get()) {
            drainRefreshIfIdle()
        }
    }

    private suspend fun drainRefreshWaiting() {
        refreshMutex.withLock {
            runQueuedRefreshesLocked()
        }
    }

    private suspend fun runQueuedRefreshesLocked() {
        while (refreshQueued.compareAndSet(true, false)) {
            try {
                if (refreshAction != null) {
                    refreshAction.invoke()
                } else {
                    HabitVaultWidget().updateAll(appContext)
                }
            } catch (_: Exception) {
                // Safe no-op when launcher/widget host is unavailable (e.g. headless unit tests).
            }
        }
    }

    override fun scheduleMidnightRefresh() {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildMidnightPendingIntent(createIfMissing = true) ?: return

        val now = nowProvider()
        val nextMidnight = now.toLocalDate()
            .plusDays(1)
            .atStartOfDay(now.zone)
        val delayMillis = Duration.between(now, nextMidnight)
            .toMillis()
            .coerceAtLeast(1_000L) + 2_000L
        val triggerAtMillis = now.toInstant().toEpochMilli() + delayMillis

        alarmManager.cancel(pendingIntent)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    override fun cancelMidnightRefresh() {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildMidnightPendingIntent(createIfMissing = false) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildMidnightPendingIntent(createIfMissing: Boolean): PendingIntent? {
        val intent = Intent(appContext, HabitWidgetMidnightReceiver::class.java).apply {
            action = ACTION_WIDGET_MIDNIGHT_REFRESH
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            appContext,
            MIDNIGHT_REQUEST_CODE,
            intent,
            flags
        )
    }

    companion object {
        const val ACTION_WIDGET_MIDNIGHT_REFRESH = "com.habitvault.app.action.WIDGET_MIDNIGHT_REFRESH"
        private const val MIDNIGHT_REQUEST_CODE = 30_001
    }
}
