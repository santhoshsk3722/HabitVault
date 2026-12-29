package com.habitvault.app.presentation.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.widget.HabitWidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

internal sealed interface WidgetToggleOutcome {
    data class Applied(val changed: Boolean) : WidgetToggleOutcome
    data object RejectedStaleDate : WidgetToggleOutcome
    data object RejectedDeleted : WidgetToggleOutcome
    data object RejectedArchived : WidgetToggleOutcome
    data class Failed(val error: Throwable) : WidgetToggleOutcome
}

class ToggleHabitActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[KEY_HABIT_ID] ?: return
        val targetCompleted = parameters[KEY_TARGET_COMPLETED] ?: return
        val dateEpochDay = parameters[KEY_DATE_EPOCH_DAY] ?: return
        val app = context.applicationContext as? HabitVaultApplication ?: return
        val container = app.container

        val outcome = executeWidgetToggle(
            habitRepository = container.habitRepository,
            currentDateProvider = container.currentDateProvider,
            widgetUpdater = container.widgetUpdater,
            habitId = habitId,
            targetCompleted = targetCompleted,
            dateEpochDay = dateEpochDay,
            mutex = toggleMutex
        )
        if (targetCompleted && outcome is WidgetToggleOutcome.Applied && outcome.changed) {
            HabitNotificationHelper.cancelHabitNotification(context, habitId)
        }
    }

    companion object {
        val KEY_HABIT_ID = ActionParameters.Key<Long>("habit_id")
        val KEY_TARGET_COMPLETED = ActionParameters.Key<Boolean>("target_completed")
        val KEY_DATE_EPOCH_DAY = ActionParameters.Key<Long>("date_epoch_day")

        private val toggleMutex = Mutex()
    }
}

internal suspend fun executeWidgetToggle(
    habitRepository: HabitRepository,
    currentDateProvider: CurrentDateProvider,
    widgetUpdater: HabitWidgetUpdater,
    habitId: Long,
    targetCompleted: Boolean,
    dateEpochDay: Long,
    mutex: Mutex = Mutex()
): WidgetToggleOutcome = mutex.withLock {
    val today = if (currentDateProvider is AndroidCurrentDateProvider) {
        currentDateProvider.refreshDateSilently()
    } else {
        currentDateProvider.refreshNow()
        currentDateProvider.currentDate.value
    }

    val renderedDate = try {
        LocalDate.ofEpochDay(dateEpochDay)
    } catch (e: Exception) {
        widgetUpdater.refreshAllNow()
        return@withLock WidgetToggleOutcome.Failed(e)
    }

    // Guard against toggling the wrong day when tapping a stale pre-midnight widget.
    if (renderedDate != today) {
        widgetUpdater.refreshAllNow()
        return@withLock WidgetToggleOutcome.RejectedStaleDate
    }

    val outcome = try {
        val habit = habitRepository.getHabitById(habitId)
        when {
            habit == null -> {
                WidgetToggleOutcome.RejectedDeleted
            }
            habit.isArchived -> {
                WidgetToggleOutcome.RejectedArchived
            }
            else -> {
                val changed = habitRepository.setHabitCompletion(
                    habitId = habitId,
                    date = renderedDate,
                    completed = targetCompleted
                )
                WidgetToggleOutcome.Applied(changed = changed)
            }
        }
    } catch (e: Exception) {
        WidgetToggleOutcome.Failed(e)
    }

    if (outcome is WidgetToggleOutcome.Applied && outcome.changed) {
        // HabitRepositoryImpl.onDataChanged already queued a refresh; await it without double-firing.
        widgetUpdater.flushPendingRefresh()
    } else {
        // Ensure stale, deleted, archived, duplicate, or errored widgets re-sync to Room truth.
        widgetUpdater.refreshAllNow()
    }

    outcome
}
