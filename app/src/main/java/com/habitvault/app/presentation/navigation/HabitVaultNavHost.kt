package com.habitvault.app.presentation.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.habitvault.app.core.di.AppContainer
import com.habitvault.app.presentation.analytics.AnalyticsScreen
import com.habitvault.app.presentation.analytics.AnalyticsViewModel
import com.habitvault.app.presentation.categories.CategoriesScreen
import com.habitvault.app.presentation.categories.CategoriesViewModel
import com.habitvault.app.presentation.dashboard.DashboardScreen
import com.habitvault.app.presentation.dashboard.DashboardViewModel
import com.habitvault.app.presentation.editor.HabitEditorScreen
import com.habitvault.app.presentation.editor.HabitEditorViewModel
import com.habitvault.app.presentation.habits.HabitsScreen
import com.habitvault.app.presentation.habits.HabitsViewModel
import com.habitvault.app.presentation.planner.PlannerScreen
import com.habitvault.app.presentation.planner.PlannerViewModel
import com.habitvault.app.presentation.settings.SettingsPlaceholderScreen
import com.habitvault.app.presentation.settings.SettingsViewModel

private const val HABIT_EDITOR_ARG_ID = "habitId"
private const val HABIT_EDITOR_ROUTE = "habit_editor?$HABIT_EDITOR_ARG_ID={$HABIT_EDITOR_ARG_ID}"
private const val CATEGORIES_ROUTE = "categories"

private fun habitEditorRoute(habitId: Long? = null): String =
    if (habitId == null) "habit_editor" else "habit_editor?$HABIT_EDITOR_ARG_ID=$habitId"

@Composable
fun HabitVaultNavHost(
    appContainer: AppContainer,
    openSettingsRequested: Boolean = false,
    onOpenSettingsHandled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()

    LaunchedEffect(openSettingsRequested) {
        if (openSettingsRequested) {
            navController.navigate(HabitVaultDestination.SETTINGS.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onOpenSettingsHandled()
        }
    }
    val currentDestination = backStackEntry?.destination
    val showBottomBar = HabitVaultDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    HabitVaultDestination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == destination.route
                        } == true
                        val label = stringResource(destination.labelResId)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(destination.iconResId),
                                    contentDescription = label
                                )
                            },
                            label = { Text(text = label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HabitVaultDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(HabitVaultDestination.DASHBOARD.route) {
                val viewModel: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.Factory(
                        observeDashboardSummaryUseCase = appContainer.observeDashboardSummaryUseCase,
                        toggleHabitCompletionUseCase = appContainer.toggleHabitCompletionUseCase,
                        currentDateProvider = appContainer.currentDateProvider,
                        addProgressEntryUseCase = appContainer.addProgressEntryUseCase,
                        updateProgressEntryUseCase = appContainer.updateProgressEntryUseCase,
                        deleteProgressEntryUseCase = appContainer.deleteProgressEntryUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                DashboardScreen(
                    uiState = uiState,
                    onAddHabit = { navController.navigate(habitEditorRoute()) },
                    onEditHabit = { habitId -> navController.navigate(habitEditorRoute(habitId)) },
                    onToggleHabit = viewModel::toggleHabitCompletion,
                    onOpenProgressDialog = viewModel::openProgressDialog,
                    onDismissProgressDialog = viewModel::dismissProgressDialog,
                    onAddProgressEntry = viewModel::addProgressEntry,
                    onUpdateProgressEntry = viewModel::updateProgressEntry,
                    onDeleteProgressEntry = viewModel::deleteProgressEntry
                )
            }

            composable(HabitVaultDestination.PLANNER.route) {
                val viewModel: PlannerViewModel = viewModel(
                    factory = PlannerViewModel.Factory(
                        observeDailyPlannerUseCase = appContainer.observeDailyPlannerUseCase,
                        currentDateProvider = appContainer.currentDateProvider,
                        saveRoutineUseCase = appContainer.saveRoutineUseCase,
                        deleteRoutineUseCase = appContainer.deleteRoutineUseCase,
                        reorderRoutinesUseCase = appContainer.reorderRoutinesUseCase,
                        assignHabitToRoutineUseCase = appContainer.assignHabitToRoutineUseCase,
                        reorderHabitsInRoutineUseCase = appContainer.reorderHabitsInRoutineUseCase,
                        completeRoutineUseCase = appContainer.completeRoutineUseCase,
                        toggleHabitCompletionUseCase = appContainer.toggleHabitCompletionUseCase,
                        addProgressEntryUseCase = appContainer.addProgressEntryUseCase,
                        updateProgressEntryUseCase = appContainer.updateProgressEntryUseCase,
                        deleteProgressEntryUseCase = appContainer.deleteProgressEntryUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                PlannerScreen(
                    uiState = uiState,
                    onAddRoutine = viewModel::openCreateRoutineDialog,
                    onEditRoutine = viewModel::openEditRoutineDialog,
                    onRequestDeleteRoutine = viewModel::requestDeleteRoutine,
                    onConfirmDeleteRoutine = viewModel::confirmDeleteRoutine,
                    onDismissDeleteDialog = viewModel::dismissDeleteDialog,
                    onOpenTemplates = viewModel::openTemplatePicker,
                    onDismissTemplates = viewModel::dismissTemplatePicker,
                    onSelectTemplate = viewModel::selectTemplate,
                    onDialogNameChange = viewModel::onDialogNameChange,
                    onDialogDescriptionChange = viewModel::onDialogDescriptionChange,
                    onDialogIconSelected = viewModel::onDialogIconSelected,
                    onDialogColorSelected = viewModel::onDialogColorSelected,
                    onDialogStartTimeChange = viewModel::onDialogStartTimeChange,
                    onDialogEndTimeChange = viewModel::onDialogEndTimeChange,
                    onSaveRoutine = viewModel::saveRoutine,
                    onDismissEditorDialog = viewModel::dismissEditorDialog,
                    onMoveRoutineUp = viewModel::moveRoutineUp,
                    onMoveRoutineDown = viewModel::moveRoutineDown,
                    onMoveHabitUp = viewModel::moveHabitUp,
                    onMoveHabitDown = viewModel::moveHabitDown,
                    onRequestMoveHabit = viewModel::requestMoveHabitToRoutine,
                    onAssignHabitToRoutine = viewModel::assignHabitToRoutine,
                    onDismissMoveHabitDialog = viewModel::dismissMoveHabitDialog,
                    onToggleHabit = viewModel::toggleHabitCompletion,
                    onEditHabit = { habitId -> navController.navigate(habitEditorRoute(habitId)) },
                    onRequestCompleteRoutine = viewModel::requestCompleteRoutine,
                    onConfirmCompleteRoutine = viewModel::confirmCompleteRoutine,
                    onDismissCompleteRoutineDialog = viewModel::dismissCompleteRoutineDialog,
                    onFeedbackShown = viewModel::consumeFeedback,
                    onOpenProgressDialog = viewModel::openProgressDialog,
                    onDismissProgressDialog = viewModel::dismissProgressDialog,
                    onAddProgressEntry = viewModel::addProgressEntry,
                    onUpdateProgressEntry = viewModel::updateProgressEntry,
                    onDeleteProgressEntry = viewModel::deleteProgressEntry
                )
            }

            composable(HabitVaultDestination.HABITS.route) {
                val viewModel: HabitsViewModel = viewModel(
                    factory = HabitsViewModel.Factory(
                        observeHabitsWithProgressUseCase = appContainer.observeHabitsWithProgressUseCase,
                        toggleHabitCompletionUseCase = appContainer.toggleHabitCompletionUseCase,
                        deleteHabitUseCase = appContainer.deleteHabitUseCase,
                        currentDateProvider = appContainer.currentDateProvider,
                        habitRepository = appContainer.habitRepository,
                        setHabitArchivedUseCase = appContainer.setHabitArchivedUseCase,
                        addProgressEntryUseCase = appContainer.addProgressEntryUseCase,
                        updateProgressEntryUseCase = appContainer.updateProgressEntryUseCase,
                        deleteProgressEntryUseCase = appContainer.deleteProgressEntryUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                HabitsScreen(
                    uiState = uiState,
                    onAddHabit = { navController.navigate(habitEditorRoute()) },
                    onEditHabit = { habitId -> navController.navigate(habitEditorRoute(habitId)) },
                    onToggleHabit = viewModel::toggleHabitCompletion,
                    onRequestDelete = viewModel::requestDeleteHabit,
                    onConfirmDelete = viewModel::confirmDeleteHabit,
                    onDismissDelete = viewModel::dismissDeleteDialog,
                    onRequestArchive = viewModel::requestArchiveHabit,
                    onConfirmArchive = viewModel::confirmArchiveHabit,
                    onDismissArchive = viewModel::dismissArchiveDialog,
                    onUnarchiveHabit = viewModel::unarchiveHabit,
                    onToggleShowArchived = viewModel::toggleShowArchived,
                    onSelectDate = viewModel::selectDate,
                    onPreviousDay = viewModel::selectPreviousDay,
                    onNextDay = viewModel::selectNextDay,
                    onJumpToToday = viewModel::jumpToToday,
                    onManageCategories = { navController.navigate(CATEGORIES_ROUTE) },
                    onOpenProgressDialog = viewModel::openProgressDialog,
                    onDismissProgressDialog = viewModel::dismissProgressDialog,
                    onAddProgressEntry = viewModel::addProgressEntry,
                    onUpdateProgressEntry = viewModel::updateProgressEntry,
                    onDeleteProgressEntry = viewModel::deleteProgressEntry
                )
            }

            composable(HabitVaultDestination.ANALYTICS.route) {
                val viewModel: AnalyticsViewModel = viewModel(
                    factory = AnalyticsViewModel.Factory(
                        observeAnalyticsUseCase = appContainer.observeAnalyticsUseCase,
                        currentDateProvider = appContainer.currentDateProvider,
                        setHabitArchivedUseCase = appContainer.setHabitArchivedUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                AnalyticsScreen(
                    uiState = uiState,
                    onSelectPeriodType = viewModel::selectPeriodType,
                    onPreviousPeriod = viewModel::selectPreviousPeriod,
                    onNextPeriod = viewModel::selectNextPeriod,
                    onSelectTrendBar = viewModel::selectTrendBar,
                    onPreviousHeatmapMonth = viewModel::selectPreviousHeatmapMonth,
                    onNextHeatmapMonth = viewModel::selectNextHeatmapMonth,
                    onSelectCalendarDate = viewModel::selectCalendarDate,
                    onUnarchiveHabit = viewModel::unarchiveHabit
                )
            }

            composable(HabitVaultDestination.SETTINGS.route) {
                val viewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        backupManager = appContainer.localBackupManager,
                        appUpdateManager = appContainer.appUpdateManager
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                SettingsPlaceholderScreen(
                    uiState = uiState,
                    suggestedBackupFileName = viewModel.suggestedBackupFileName(),
                    onManageCategories = { navController.navigate(CATEGORIES_ROUTE) },
                    onExportBackup = viewModel::exportBackup,
                    onImportBackupSelected = viewModel::inspectBackupForRestore,
                    onConfirmRestore = viewModel::confirmRestore,
                    onDismissRestore = viewModel::dismissRestoreDialog,
                    onFeedbackShown = viewModel::consumeFeedback,
                    onCheckForUpdates = viewModel::checkForUpdates,
                    onDownloadUpdate = viewModel::downloadUpdate,
                    onRemindLaterUpdate = viewModel::remindLaterForUpdate,
                    onAwaitingInstallPermission = viewModel::markAwaitingInstallPermission,
                    onInstallLaunched = viewModel::markInstallLaunched,
                    onInstallCancelled = viewModel::handleInstallCancelled,
                    onInstallLaunchFailed = viewModel::handleInstallLaunchFailed
                )
            }

            composable(
                route = HABIT_EDITOR_ROUTE,
                arguments = listOf(
                    navArgument(HABIT_EDITOR_ARG_ID) {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) { entry ->
                val rawId = entry.arguments?.getLong(HABIT_EDITOR_ARG_ID) ?: -1L
                val editingId = rawId.takeIf { it > 0L }
                val viewModel: HabitEditorViewModel = viewModel(
                    factory = HabitEditorViewModel.Factory(
                        editingHabitId = editingId,
                        habitRepository = appContainer.habitRepository,
                        saveHabitUseCase = appContainer.saveHabitUseCase,
                        deleteHabitUseCase = appContainer.deleteHabitUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                HabitEditorScreen(
                    uiState = uiState,
                    onNameChange = viewModel::onNameChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onCategorySelected = viewModel::onCategorySelected,
                    onRoutineSelected = viewModel::onRoutineSelected,
                    onIconSelected = viewModel::onIconSelected,
                    onColorSelected = viewModel::onColorSelected,
                    onFrequencyTypeSelected = viewModel::onFrequencyTypeSelected,
                    onToggleWeekday = viewModel::onToggleWeekday,
                    onWeeklyTargetChange = viewModel::onWeeklyTargetChange,
                    onReminderEnabledChange = viewModel::onReminderEnabledChange,
                    onReminderTimeChange = viewModel::onReminderTimeChange,
                    onStartDateChange = viewModel::onStartDateChange,
                    onTrackingTypeSelected = viewModel::onTrackingTypeSelected,
                    onTargetValueChange = viewModel::onTargetValueChange,
                    onTargetUnitChange = viewModel::onTargetUnitChange,
                    onTargetDescriptionChange = viewModel::onTargetDescriptionChange,
                    onSave = viewModel::save,
                    onCancel = { navController.popBackStack() },
                    onRequestDelete = viewModel::requestDelete,
                    onConfirmDelete = viewModel::confirmDelete,
                    onDismissDelete = viewModel::dismissDeleteDialog,
                    onManageCategories = { navController.navigate(CATEGORIES_ROUTE) },
                    onRescheduleReminders = {
                        coroutineScope.launch(Dispatchers.IO) {
                            val activeHabits = appContainer.habitRepository.getActiveHabitsSnapshot()
                            appContainer.reminderScheduler.rescheduleAll(activeHabits)
                        }
                    },
                    onFinished = { navController.popBackStack() }
                )
            }

            composable(CATEGORIES_ROUTE) {
                val viewModel: CategoriesViewModel = viewModel(
                    factory = CategoriesViewModel.Factory(
                        habitRepository = appContainer.habitRepository,
                        saveCategoryUseCase = appContainer.saveCategoryUseCase,
                        deleteCategoryUseCase = appContainer.deleteCategoryUseCase,
                        reorderCategoriesUseCase = appContainer.reorderCategoriesUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                CategoriesScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onAddCategory = viewModel::openCreateDialog,
                    onEditCategory = viewModel::openEditDialog,
                    onMoveUp = viewModel::moveCategoryUp,
                    onMoveDown = viewModel::moveCategoryDown,
                    onRequestDelete = viewModel::requestDeleteCategory,
                    onConfirmDelete = viewModel::confirmDeleteCategory,
                    onDismissDelete = viewModel::dismissDeleteDialog,
                    onDialogNameChange = viewModel::onDialogNameChange,
                    onDialogIconSelected = viewModel::onDialogIconSelected,
                    onDialogColorSelected = viewModel::onDialogColorSelected,
                    onSaveCategory = viewModel::saveCategory,
                    onDismissEditorDialog = viewModel::dismissEditorDialog,
                    onFeedbackShown = viewModel::consumeFeedback
                )
            }
        }
    }
}
