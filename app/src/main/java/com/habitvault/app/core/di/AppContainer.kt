package com.habitvault.app.core.di

import android.content.Context
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.data.update.AppUpdateManager
import com.habitvault.app.data.update.UpdateWorkScheduler
import com.habitvault.app.data.update.WorkManagerUpdateScheduler
import com.habitvault.app.data.widget.GlanceHabitWidgetUpdater
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.usecase.BuildWidgetSnapshotUseCase
import com.habitvault.app.domain.usecase.DeleteCategoryUseCase
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.ObserveAnalyticsUseCase
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.ReorderCategoriesUseCase
import com.habitvault.app.domain.usecase.SaveCategoryUseCase
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.domain.widget.HabitWidgetUpdater

class AppContainer(context: Context) {
    val database: HabitVaultDatabase by lazy {
        HabitVaultDatabase.create(context)
    }

    val updateWorkScheduler: UpdateWorkScheduler by lazy {
        WorkManagerUpdateScheduler(context)
    }

    val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = context,
            workScheduler = updateWorkScheduler
        )
    }

    val widgetUpdater: HabitWidgetUpdater by lazy {
        GlanceHabitWidgetUpdater(context)
    }

    val currentDateProvider: AndroidCurrentDateProvider by lazy {
        AndroidCurrentDateProvider(
            context = context,
            onDateChanged = { widgetUpdater.requestRefresh() }
        )
    }

    val reminderScheduler: HabitReminderScheduler by lazy {
        AndroidHabitReminderScheduler(context)
    }

    val habitRepository: HabitRepository by lazy {
        HabitRepositoryImpl(
            database = database,
            onDataChanged = { widgetUpdater.requestRefresh() }
        )
    }

    val buildWidgetSnapshotUseCase: BuildWidgetSnapshotUseCase by lazy {
        BuildWidgetSnapshotUseCase(habitRepository)
    }

    val localBackupManager: LocalBackupManager by lazy {
        LocalBackupManager(
            context = context,
            database = database,
            habitRepository = habitRepository,
            reminderScheduler = reminderScheduler,
            currentDateProvider = currentDateProvider,
            onDataRestored = { widgetUpdater.requestRefresh() }
        )
    }

    val observeHabitsUseCase: ObserveHabitsUseCase by lazy {
        ObserveHabitsUseCase(habitRepository)
    }

    val observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase by lazy {
        ObserveHabitsWithProgressUseCase(habitRepository)
    }

    val observeDashboardSummaryUseCase: ObserveDashboardSummaryUseCase by lazy {
        ObserveDashboardSummaryUseCase(habitRepository)
    }

    val observeAnalyticsUseCase: ObserveAnalyticsUseCase by lazy {
        ObserveAnalyticsUseCase(habitRepository)
    }

    val saveHabitUseCase: SaveHabitUseCase by lazy {
        SaveHabitUseCase(habitRepository, reminderScheduler)
    }

    val deleteHabitUseCase: DeleteHabitUseCase by lazy {
        DeleteHabitUseCase(habitRepository, reminderScheduler)
    }

    val setHabitArchivedUseCase: SetHabitArchivedUseCase by lazy {
        SetHabitArchivedUseCase(habitRepository, reminderScheduler)
    }

    val toggleHabitCompletionUseCase: ToggleHabitCompletionUseCase by lazy {
        ToggleHabitCompletionUseCase(
            habitRepository = habitRepository,
            currentDateProvider = currentDateProvider,
            onCompletedToday = { habitId ->
                HabitNotificationHelper.cancelHabitNotification(context, habitId)
            }
        )
    }

    val saveCategoryUseCase: SaveCategoryUseCase by lazy {
        SaveCategoryUseCase(habitRepository)
    }

    val deleteCategoryUseCase: DeleteCategoryUseCase by lazy {
        DeleteCategoryUseCase(habitRepository)
    }

    val reorderCategoriesUseCase: ReorderCategoriesUseCase by lazy {
        ReorderCategoriesUseCase(habitRepository)
    }
}
