package com.habitvault.app.core.di

import android.content.Context
import com.habitvault.app.data.ai.AiCredentialStore
import com.habitvault.app.data.ai.AiPreferencesStore
import com.habitvault.app.data.ai.AiRepositoryImpl
import com.habitvault.app.data.ai.OpenAiCompatibleCloudProvider
import com.habitvault.app.data.ai.WeeklyReviewDismissalStore
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.demo.DemoDataManager
import com.habitvault.app.data.detection.DetectionPreferencesStore
import com.habitvault.app.data.detection.DetectionTestLabEngine
import com.habitvault.app.data.detection.PendingTransactionManager
import com.habitvault.app.data.testcentre.DeviceValidationStore
import com.habitvault.app.data.testcentre.TestCentreEngine
import com.habitvault.app.data.detection.TransactionDetectionRepositoryImpl
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.settings.AppearancePreferencesStore
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.time.AndroidCurrentDateProvider
import com.habitvault.app.data.update.AppUpdateManager
import com.habitvault.app.data.update.UpdateWorkScheduler
import com.habitvault.app.data.update.WorkManagerUpdateScheduler
import com.habitvault.app.data.widget.GlanceHabitWidgetUpdater
import com.habitvault.app.domain.ai.AiProvider
import com.habitvault.app.domain.ai.AiRepository
import com.habitvault.app.domain.ai.GenerateHabitSuggestionsUseCase
import com.habitvault.app.domain.ai.GenerateProductivityAdviceUseCase
import com.habitvault.app.domain.ai.GenerateRoutineSuggestionsUseCase
import com.habitvault.app.domain.ai.GenerateWeeklyInsightsUseCase
import com.habitvault.app.domain.detection.TransactionDetectionRepository
import com.habitvault.app.domain.finance.FinanceRepository
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.habitvault.app.domain.usecase.AddProgressEntryUseCase
import com.habitvault.app.domain.usecase.AssignHabitToRoutineUseCase
import com.habitvault.app.domain.usecase.BuildWidgetSnapshotUseCase
import com.habitvault.app.domain.usecase.CompleteRoutineUseCase
import com.habitvault.app.domain.usecase.DeleteCategoryUseCase
import com.habitvault.app.domain.usecase.DeleteHabitUseCase
import com.habitvault.app.domain.usecase.DeleteProgressEntryUseCase
import com.habitvault.app.domain.usecase.DeleteRoutineUseCase
import com.habitvault.app.domain.usecase.ObserveAnalyticsUseCase
import com.habitvault.app.domain.usecase.ObserveDailyPlannerUseCase
import com.habitvault.app.domain.usecase.ObserveDashboardSummaryUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsUseCase
import com.habitvault.app.domain.usecase.ObserveHabitsWithProgressUseCase
import com.habitvault.app.domain.usecase.ReorderCategoriesUseCase
import com.habitvault.app.domain.usecase.ReorderHabitsInRoutineUseCase
import com.habitvault.app.domain.usecase.ReorderRoutinesUseCase
import com.habitvault.app.domain.usecase.SaveCategoryUseCase
import com.habitvault.app.domain.usecase.SaveHabitUseCase
import com.habitvault.app.domain.usecase.SaveRoutineUseCase
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import com.habitvault.app.domain.usecase.ToggleHabitCompletionUseCase
import com.habitvault.app.domain.usecase.UpdateProgressEntryUseCase
import com.habitvault.app.domain.widget.HabitWidgetUpdater

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: HabitVaultDatabase by lazy {
        HabitVaultDatabase.create(appContext)
    }

    val financeRepository: FinanceRepository by lazy {
        FinanceRepositoryImpl(database = database)
    }

    val detectionPreferencesStore: DetectionPreferencesStore by lazy {
        DetectionPreferencesStore(appContext)
    }

    val transactionDetectionRepository: TransactionDetectionRepository by lazy {
        TransactionDetectionRepositoryImpl(database = database)
    }

    val pendingTransactionManager: PendingTransactionManager by lazy {
        PendingTransactionManager(
            context = appContext,
            preferencesStore = detectionPreferencesStore,
            detectionRepository = transactionDetectionRepository
        )
    }

    val detectionTestLabEngine: DetectionTestLabEngine by lazy {
        DetectionTestLabEngine(context = appContext)
    }

    val deviceValidationStore: DeviceValidationStore by lazy {
        DeviceValidationStore(context = appContext)
    }

    val testCentreEngine: TestCentreEngine by lazy {
        TestCentreEngine(
            context = appContext,
            realDatabase = database,
            detectionLabEngine = detectionTestLabEngine
        )
    }

    private fun handleHabitCompletedToday(habitId: Long) {
        HabitNotificationHelper.cancelHabitNotification(appContext, habitId)
        val today = currentDateProvider.currentDate.value
        appScope.launch {
            runCatching { financeRepository.evaluateHabitSavingsRules(habitId, today) }
        }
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
            onCompletedToday = ::handleHabitCompletedToday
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

    val observeDailyPlannerUseCase: ObserveDailyPlannerUseCase by lazy {
        ObserveDailyPlannerUseCase(habitRepository)
    }

    val saveRoutineUseCase: SaveRoutineUseCase by lazy {
        SaveRoutineUseCase(habitRepository)
    }

    val deleteRoutineUseCase: DeleteRoutineUseCase by lazy {
        DeleteRoutineUseCase(habitRepository)
    }

    val reorderRoutinesUseCase: ReorderRoutinesUseCase by lazy {
        ReorderRoutinesUseCase(habitRepository)
    }

    val assignHabitToRoutineUseCase: AssignHabitToRoutineUseCase by lazy {
        AssignHabitToRoutineUseCase(habitRepository)
    }

    val reorderHabitsInRoutineUseCase: ReorderHabitsInRoutineUseCase by lazy {
        ReorderHabitsInRoutineUseCase(habitRepository)
    }

    val completeRoutineUseCase: CompleteRoutineUseCase by lazy {
        CompleteRoutineUseCase(
            habitRepository = habitRepository,
            currentDateProvider = currentDateProvider,
            onHabitCompletedToday = ::handleHabitCompletedToday
        )
    }

    val addProgressEntryUseCase: AddProgressEntryUseCase by lazy {
        AddProgressEntryUseCase(
            habitRepository = habitRepository,
            currentDateProvider = currentDateProvider,
            onTargetCompletedToday = ::handleHabitCompletedToday
        )
    }

    val updateProgressEntryUseCase: UpdateProgressEntryUseCase by lazy {
        UpdateProgressEntryUseCase(habitRepository)
    }

    val deleteProgressEntryUseCase: DeleteProgressEntryUseCase by lazy {
        DeleteProgressEntryUseCase(habitRepository)
    }

    val demoDataManager: DemoDataManager by lazy {
        DemoDataManager(
            database = database,
            currentDateProvider = currentDateProvider,
            onDataChanged = { widgetUpdater.requestRefresh() }
        )
    }

    val aiPreferencesStore: AiPreferencesStore by lazy {
        AiPreferencesStore(context)
    }

    val aiCredentialStore: AiCredentialStore by lazy {
        AiCredentialStore(context)
    }

    val aiProvider: AiProvider by lazy {
        OpenAiCompatibleCloudProvider()
    }

    val aiRepository: AiRepository by lazy {
        AiRepositoryImpl(
            preferencesStore = aiPreferencesStore,
            credentialStore = aiCredentialStore,
            provider = aiProvider
        )
    }

    val generateHabitSuggestionsUseCase: GenerateHabitSuggestionsUseCase by lazy {
        GenerateHabitSuggestionsUseCase(aiRepository)
    }

    val generateRoutineSuggestionsUseCase: GenerateRoutineSuggestionsUseCase by lazy {
        GenerateRoutineSuggestionsUseCase(aiRepository)
    }

    val generateWeeklyInsightsUseCase: GenerateWeeklyInsightsUseCase by lazy {
        GenerateWeeklyInsightsUseCase(aiRepository)
    }

    val generateProductivityAdviceUseCase: GenerateProductivityAdviceUseCase by lazy {
        GenerateProductivityAdviceUseCase(aiRepository)
    }

    val weeklyReviewDismissalStore: WeeklyReviewDismissalStore by lazy {
        WeeklyReviewDismissalStore(context)
    }

    val appearancePreferencesStore: AppearancePreferencesStore by lazy {
        AppearancePreferencesStore(context)
    }
}
