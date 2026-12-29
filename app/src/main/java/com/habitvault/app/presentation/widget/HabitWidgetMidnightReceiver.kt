package com.habitvault.app.presentation.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.data.widget.GlanceHabitWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HabitWidgetMidnightReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GlanceHabitWidgetUpdater.ACTION_WIDGET_MIDNIGHT_REFRESH) return
        val app = context.applicationContext as? HabitVaultApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handleMidnightRefresh(context)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    internal companion object {
        suspend fun handleMidnightRefresh(context: Context) {
            val app = context.applicationContext as? HabitVaultApplication ?: return
            val container = app.container
            val widgetIds = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, HabitVaultWidgetReceiver::class.java))
            if (widgetIds.isEmpty()) {
                // Self-heal: do not keep scheduling midnight alarms if no widget is pinned.
                container.widgetUpdater.cancelMidnightRefresh()
                return
            }

            container.currentDateProvider.refreshDateSilently()
            container.widgetUpdater.refreshAllNow()
            container.widgetUpdater.scheduleMidnightRefresh()
        }
    }
}
