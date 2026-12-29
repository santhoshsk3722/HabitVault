package com.habitvault.app.core.di

import android.content.Context
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository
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

class AppContainer(context: Context) {
    val database: HabitVaultDatabase by lazy {
        HabitVaultDatabase.create(context)
    }

    val currentDateProvider: AndroidCurrentDateProvider by lazy {
        AndroidCurrentDateProvider(context)
    }

    val reminderScheduler: HabitReminderScheduler by lazy {
        AndroidHabitReminderScheduler(context)
    }

    val habitRepository: HabitRepository by lazy {
        HabitRepositoryImpl(database)
    }

    val localBackupManager: LocalBackupManager by lazy {
        LocalBackupManager(
            context = context,
            database = database,
            habitRepository = habitRepository,
            reminderScheduler = reminderScheduler,
            currentDateProvider = currentDateProvider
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
        ToggleHabitCompletionUseCase(habitRepository)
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
