package com.habitvault.app.presentation.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.habitvault.app.HabitVaultApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HabitVaultWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitVaultWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val app = context.applicationContext as? HabitVaultApplication ?: return
        app.container.widgetUpdater.scheduleMidnightRefresh()

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.currentDateProvider.refreshDateSilently()
                app.container.widgetUpdater.refreshAllNow()
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        ensureMidnightAlarmForUpdate(context, appWidgetIds)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val app = context.applicationContext as? HabitVaultApplication ?: return
        app.container.widgetUpdater.cancelMidnightRefresh()
    }

    internal companion object {
        fun ensureMidnightAlarmForUpdate(context: Context, appWidgetIds: IntArray) {
            val app = context.applicationContext as? HabitVaultApplication ?: return
            if (appWidgetIds.isNotEmpty()) {
                // Recover/re-arm the midnight alarm in case it was cleared without a boot broadcast.
                app.container.widgetUpdater.scheduleMidnightRefresh()
            }
        }
    }
}
