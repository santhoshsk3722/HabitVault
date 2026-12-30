package com.habitvault.app.presentation.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.YearMonth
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
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceOverview
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.MotionSpec
import com.habitvault.app.presentation.detection.DetectionTestLabScreen
import com.habitvault.app.presentation.testcentre.TestCentreScreen
import com.habitvault.app.presentation.testcentre.TestCentreViewModel
import com.habitvault.app.presentation.money.MoneyVaultScreen
import com.habitvault.app.presentation.money.MoneyVaultViewModel
import com.habitvault.app.presentation.settings.AppearanceSettingsScreen
import com.habitvault.app.presentation.ai.AiAssistantScreen
import com.habitvault.app.presentation.ai.AiAssistantViewModel
import com.habitvault.app.presentation.review.WeeklyReviewScreen
import com.habitvault.app.presentation.review.WeeklyReviewViewModel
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
private const val AI_ASSISTANT_ROUTE = "ai_assistant"
private const val WEEKLY_REVIEW_ROUTE = "weekly_review"
private const val APPEARANCE_SETTINGS_ROUTE = "appearance_settings"
private const val TEST_LAB_ROUTE = "detection_test_lab"
private const val TEST_CENTRE_ROUTE = "test_centre"

private fun habitEditorRoute(habitId: Long? = null): String =
    if (habitId == null) "habit_editor" else "habit_editor?$HABIT_EDITOR_ARG_ID=$habitId"

@Composable
fun HabitVaultNavHost(
    appContainer: AppContainer,
    openSettingsRequested: Boolean = false,
    onOpenSettingsHandled: () -> Unit = {},
    openMoneyPendingRequested: Boolean = false,
    onOpenMoneyPendingHandled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    var showMoreNavSheet by remember { mutableStateOf(false) }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openSettingsRequested) {
        if (openSettingsRequested) {
            navigateToTab(HabitVaultDestination.SETTINGS.route)
            onOpenSettingsHandled()
        }
    }
    LaunchedEffect(openMoneyPendingRequested) {
        if (openMoneyPendingRequested) {
            navigateToTab(HabitVaultDestination.MONEY.route)
        }
    }
    val currentDestination = backStackEntry?.destination
    val showBottomBar = HabitVaultDestination.entries.any { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    }
    val motion = LocalMotionConfig.current
    var pendingQuickAddType by remember { mutableStateOf<TransactionType?>(null) }
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val useCompactMoreOverflow = screenWidthDp < 360

    val financeOverviewFlow = remember(appContainer) {
        val fin = appContainer.financeRepository
        combine(
            combine(
                fin.observeCategories(),
                fin.observeTransactions(),
                fin.observeBudgets()
            ) { c, t, b -> Triple(c, t, b) },
            combine(
                fin.observeSavingsGoals(),
                fin.observeSavingsContributions(),
                appContainer.currentDateProvider.currentDate
            ) { g, sc, today -> Triple(g, sc, today) }
        ) { (cats, tx, budgets), (goals, contribs, today) ->
            FinanceAnalyticsCalculator.buildOverview(
                anchorMonth = YearMonth.from(today),
                transactions = tx,
                categories = cats,
                budgets = budgets,
                goals = goals,
                contributions = contribs
            )
        }
    }
    val financeOverview by financeOverviewFlow.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (showBottomBar) {
                androidx.compose.foundation.layout.Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        val visibleDestinations = if (useCompactMoreOverflow) {
                            listOf(
                                HabitVaultDestination.DASHBOARD,
                                HabitVaultDestination.HABITS,
                                HabitVaultDestination.MONEY,
                                HabitVaultDestination.ANALYTICS
                            )
                        } else {
                            HabitVaultDestination.entries
                        }
                        visibleDestinations.forEach { destination ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == destination.route
                            } == true
                            val label = stringResource(destination.labelResId)
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) motion.navIconSelectedScale else 1f,
                                animationSpec = motion.snappySpring(),
                                label = "navIconScale_${destination.route}"
                            )
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(destination.route) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconResId),
                                        contentDescription = label,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                        if (useCompactMoreOverflow) {
                            val overflowSelected = currentDestination?.hierarchy?.any {
                                it.route == HabitVaultDestination.SOCIAL.route || it.route == HabitVaultDestination.SETTINGS.route
                            } == true
                            val moreLabel = stringResource(com.habitvault.app.R.string.nav_more)
                            NavigationBarItem(
                                selected = overflowSelected,
                                onClick = { showMoreNavSheet = true },
                                icon = {
                                    Icon(
                                        painter = painterResource(com.habitvault.app.R.drawable.ic_nav_settings),
                                        contentDescription = moreLabel
                                    )
                                },
                                label = {
                                    Text(
                                        text = moreLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HabitVaultDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                fadeIn(motion.standardTween(MotionSpec.NORMAL_MS))
            },
            exitTransition = {
                fadeOut(motion.standardTween(MotionSpec.FAST_MS))
            },
            popEnterTransition = {
                if (!motion.effectiveAnimationsEnabled) fadeIn(motion.standardTween(0))
                else fadeIn(motion.standardTween(MotionSpec.NORMAL_MS)) +
                    slideInHorizontally(motion.snappySpring()) { -it / 16 }
            },
            popExitTransition = {
                if (!motion.effectiveAnimationsEnabled) fadeOut(motion.standardTween(0))
                else fadeOut(motion.standardTween(MotionSpec.FAST_MS)) +
                    slideOutHorizontally(motion.snappySpring()) { it / 16 }
            }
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
                    onDeleteProgressEntry = viewModel::deleteProgressEntry,
                    onOpenAiAssistant = { navController.navigate(AI_ASSISTANT_ROUTE) },
                    onOpenWeeklyReview = { navController.navigate(WEEKLY_REVIEW_ROUTE) },
                    financeOverview = financeOverview,
                    onOpenMoney = { navigateToTab(HabitVaultDestination.MONEY.route) },
                    onQuickAddExpense = {
                        pendingQuickAddType = TransactionType.EXPENSE
                        navigateToTab(HabitVaultDestination.MONEY.route)
                    },
                    onQuickAddIncome = {
                        pendingQuickAddType = TransactionType.INCOME
                        navigateToTab(HabitVaultDestination.MONEY.route)
                    },
                    onOpenProfile = { navigateToTab(HabitVaultDestination.SETTINGS.route) },
                    onOpenNotifications = { navigateToTab(HabitVaultDestination.SETTINGS.route) }
                )
            }

            composable(HabitVaultDestination.MONEY.route) {
                val moneyVm: MoneyVaultViewModel = viewModel(
                    factory = MoneyVaultViewModel.Factory(
                        financeRepository = appContainer.financeRepository,
                        habitRepository = appContainer.habitRepository,
                        currentDateProvider = appContainer.currentDateProvider,
                        detectionRepository = appContainer.transactionDetectionRepository
                    )
                )
                val moneyState by moneyVm.uiState.collectAsStateWithLifecycle()
                MoneyVaultScreen(
                    uiState = moneyState,
                    initialQuickAddType = pendingQuickAddType,
                    onQuickAddHandled = { pendingQuickAddType = null },
                    initialOpenPending = openMoneyPendingRequested,
                    onOpenPendingHandled = onOpenMoneyPendingHandled,
                    onSelectTab = moneyVm::selectTab,
                    onPreviousMonth = moneyVm::previousMonth,
                    onNextMonth = moneyVm::nextMonth,
                    onSearchChange = moneyVm::onSearchChange,
                    onSelectTypeFilter = moneyVm::selectTypeFilter,
                    onSaveTransaction = moneyVm::saveTransaction,
                    onDeleteTransaction = moneyVm::deleteTransaction,
                    onSaveBudget = moneyVm::saveBudget,
                    onCopyBudgetsFromPreviousMonth = moneyVm::copyBudgetsFromPreviousMonth,
                    onDeleteBudget = moneyVm::deleteBudget,
                    onCreateRecurring = moneyVm::createRecurringRule,
                    onUpdateRecurring = moneyVm::updateRecurringRule,
                    onSetRecurringStatus = moneyVm::setRecurringStatus,
                    onDeleteRecurring = moneyVm::deleteRecurringRule,
                    onCreateGoal = moneyVm::createSavingsGoal,
                    onUpdateGoal = moneyVm::updateSavingsGoal,
                    onSetGoalStatus = moneyVm::setSavingsGoalStatus,
                    onReverseContribution = moneyVm::reverseContribution,
                    onAddContribution = moneyVm::addContribution,
                    onDeleteGoal = moneyVm::deleteSavingsGoal,
                    onConfirmReward = moneyVm::confirmReward,
                    onDismissReward = moneyVm::dismissReward,
                    onCreateHabitRule = moneyVm::createHabitSavingsRule,
                    onToggleHabitRule = moneyVm::toggleHabitSavingsRule,
                    onDeleteHabitRule = moneyVm::deleteHabitSavingsRule,
                    onConfirmPending = moneyVm::confirmPendingTransaction,
                    onIgnorePending = moneyVm::ignorePendingTransaction,
                    onMarkPendingAlreadyRecorded = moneyVm::markPendingAlreadyRecorded,
                    onFeedbackShown = moneyVm::consumeFeedback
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
                    onDeleteProgressEntry = viewModel::deleteProgressEntry,
                    routinesContent = {
                        val plannerVm: PlannerViewModel = viewModel(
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
                        val plannerState by plannerVm.uiState.collectAsStateWithLifecycle()
                        PlannerScreen(
                            uiState = plannerState,
                            onAddRoutine = plannerVm::openCreateRoutineDialog,
                            onEditRoutine = plannerVm::openEditRoutineDialog,
                            onRequestDeleteRoutine = plannerVm::requestDeleteRoutine,
                            onConfirmDeleteRoutine = plannerVm::confirmDeleteRoutine,
                            onDismissDeleteDialog = plannerVm::dismissDeleteDialog,
                            onOpenTemplates = plannerVm::openTemplatePicker,
                            onDismissTemplates = plannerVm::dismissTemplatePicker,
                            onSelectTemplate = plannerVm::selectTemplate,
                            onDialogNameChange = plannerVm::onDialogNameChange,
                            onDialogDescriptionChange = plannerVm::onDialogDescriptionChange,
                            onDialogIconSelected = plannerVm::onDialogIconSelected,
                            onDialogColorSelected = plannerVm::onDialogColorSelected,
                            onDialogStartTimeChange = plannerVm::onDialogStartTimeChange,
                            onDialogEndTimeChange = plannerVm::onDialogEndTimeChange,
                            onSaveRoutine = plannerVm::saveRoutine,
                            onDismissEditorDialog = plannerVm::dismissEditorDialog,
                            onMoveRoutineUp = plannerVm::moveRoutineUp,
                            onMoveRoutineDown = plannerVm::moveRoutineDown,
                            onMoveHabitUp = plannerVm::moveHabitUp,
                            onMoveHabitDown = plannerVm::moveHabitDown,
                            onRequestMoveHabit = plannerVm::requestMoveHabitToRoutine,
                            onAssignHabitToRoutine = plannerVm::assignHabitToRoutine,
                            onDismissMoveHabitDialog = plannerVm::dismissMoveHabitDialog,
                            onToggleHabit = plannerVm::toggleHabitCompletion,
                            onEditHabit = { habitId -> navController.navigate(habitEditorRoute(habitId)) },
                            onRequestCompleteRoutine = plannerVm::requestCompleteRoutine,
                            onConfirmCompleteRoutine = plannerVm::confirmCompleteRoutine,
                            onDismissCompleteRoutineDialog = plannerVm::dismissCompleteRoutineDialog,
                            onFeedbackShown = plannerVm::consumeFeedback,
                            onOpenProgressDialog = plannerVm::openProgressDialog,
                            onDismissProgressDialog = plannerVm::dismissProgressDialog,
                            onAddProgressEntry = plannerVm::addProgressEntry,
                            onUpdateProgressEntry = plannerVm::updateProgressEntry,
                            onDeleteProgressEntry = plannerVm::deleteProgressEntry
                        )
                    }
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
                    onUnarchiveHabit = viewModel::unarchiveHabit,
                    financeOverview = financeOverview
                )
            }

            composable(HabitVaultDestination.SOCIAL.route) {
                com.habitvault.app.presentation.social.SocialScreen(
                    onOpenProfilePrivacy = { navigateToTab(HabitVaultDestination.SETTINGS.route) }
                )
            }

            composable(HabitVaultDestination.SETTINGS.route) {
                val viewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        backupManager = appContainer.localBackupManager,
                        appUpdateManager = appContainer.appUpdateManager,
                        demoDataManager = appContainer.demoDataManager
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val detectionPrefs by appContainer.detectionPreferencesStore.preferences.collectAsStateWithLifecycle()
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
                    onInstallLaunchFailed = viewModel::handleInstallLaunchFailed,
                    onOpenAiAssistant = { navController.navigate(AI_ASSISTANT_ROUTE) },
                    onOpenAppearanceSettings = { navController.navigate(APPEARANCE_SETTINGS_ROUTE) },
                    onLoadDemoData = viewModel::loadDemoData,
                    onResetDemoData = viewModel::resetDemoData,
                    onRemoveDemoData = viewModel::removeDemoData,
                    detectionPreferences = detectionPrefs,
                    onUpdateDetectionPreferences = appContainer.detectionPreferencesStore::update,
                    onClearPendingDetections = {
                        coroutineScope.launch(Dispatchers.IO) {
                            appContainer.transactionDetectionRepository.clearAllPending()
                        }
                    },
                    onOpenDetectionTestLab = { navController.navigate(TEST_LAB_ROUTE) },
                    onOpenTestCentre = { navController.navigate(TEST_CENTRE_ROUTE) }
                )
            }

            composable(TEST_CENTRE_ROUTE) {
                val testCentreVm: TestCentreViewModel = viewModel(
                    factory = TestCentreViewModel.Factory(
                        engine = appContainer.testCentreEngine,
                        deviceValidationStore = appContainer.deviceValidationStore
                    )
                )
                val tcState by testCentreVm.uiState.collectAsStateWithLifecycle()
                TestCentreScreen(
                    uiState = tcState,
                    onSelectTab = testCentreVm::selectTab,
                    onSelectCategory = testCentreVm::selectCategory,
                    onRunAll = testCentreVm::runAll,
                    onRunSingle = testCentreVm::runSingle,
                    onRerunFailed = testCentreVm::rerunFailed,
                    onCancelRun = testCentreVm::cancelRun,
                    onUpdateDeviceCheck = testCentreVm::updateDeviceCheckStatus,
                    onResetDeviceChecks = testCentreVm::resetDeviceChecks,
                    onExportReport = testCentreVm::exportDiagnosticReport,
                    onFeedbackShown = testCentreVm::consumeFeedback,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(TEST_LAB_ROUTE) {
                val detectionPrefs by appContainer.detectionPreferencesStore.preferences.collectAsStateWithLifecycle()
                DetectionTestLabScreen(
                    engine = appContainer.detectionTestLabEngine,
                    detectionPreferences = detectionPrefs,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(APPEARANCE_SETTINGS_ROUTE) {
                val prefs by appContainer.appearancePreferencesStore.preferences.collectAsStateWithLifecycle()
                AppearanceSettingsScreen(
                    preferences = prefs,
                    onUpdate = appContainer.appearancePreferencesStore::update,
                    onResetToDefaults = appContainer.appearancePreferencesStore::resetToDefaults,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AI_ASSISTANT_ROUTE) {
                val viewModel: AiAssistantViewModel = viewModel(
                    factory = AiAssistantViewModel.Factory(
                        habitRepository = appContainer.habitRepository,
                        currentDateProvider = appContainer.currentDateProvider,
                        aiRepository = appContainer.aiRepository,
                        generateHabitSuggestionsUseCase = appContainer.generateHabitSuggestionsUseCase,
                        generateRoutineSuggestionsUseCase = appContainer.generateRoutineSuggestionsUseCase,
                        generateWeeklyInsightsUseCase = appContainer.generateWeeklyInsightsUseCase,
                        generateProductivityAdviceUseCase = appContainer.generateProductivityAdviceUseCase,
                        saveHabitUseCase = appContainer.saveHabitUseCase,
                        saveRoutineUseCase = appContainer.saveRoutineUseCase
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                AiAssistantScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onSelectTab = viewModel::selectTab,
                    onUpdatePreferences = viewModel::updatePreferences,
                    onResetPreferences = viewModel::resetPreferences,
                    onSaveApiKey = viewModel::saveApiKey,
                    onRemoveApiKey = viewModel::removeApiKey,
                    onTestConnection = viewModel::testConnection,
                    onGenerateHabits = viewModel::generateHabits,
                    onApproveHabit = viewModel::approveHabitSuggestion,
                    onRejectHabit = viewModel::rejectHabitSuggestion,
                    onGenerateRoutine = viewModel::generateRoutine,
                    onApproveRoutine = viewModel::approveRoutineSuggestion,
                    onRejectRoutine = viewModel::rejectRoutineSuggestion,
                    onAskCoach = viewModel::askCoach,
                    onGenerateWeeklySummary = viewModel::generateCloudWeeklySummary,
                    onClearSuggestions = viewModel::clearAiSuggestions,
                    onFeedbackShown = viewModel::consumeFeedback,
                    onErrorShown = viewModel::consumeError,
                    onOpenWeeklyReview = { navController.navigate(WEEKLY_REVIEW_ROUTE) }
                )
            }

            composable(WEEKLY_REVIEW_ROUTE) {
                val viewModel: WeeklyReviewViewModel = viewModel(
                    factory = WeeklyReviewViewModel.Factory(
                        habitRepository = appContainer.habitRepository,
                        currentDateProvider = appContainer.currentDateProvider,
                        dismissalStore = appContainer.weeklyReviewDismissalStore,
                        saveHabitUseCase = appContainer.saveHabitUseCase,
                        aiRepository = appContainer.aiRepository
                    )
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                WeeklyReviewScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onPreviousWeek = viewModel::selectPreviousWeek,
                    onNextWeek = viewModel::selectNextWeek,
                    onToggleDemoPreview = viewModel::toggleDemoPreview,
                    onDismissRecommendation = viewModel::dismissRecommendation,
                    onResetDismissed = viewModel::resetDismissedRecommendations,
                    onRequestApplyRecommendation = viewModel::requestApplyRecommendation,
                    onConfirmApplyTarget = viewModel::confirmApplyTargetAdjustment,
                    onDismissApplyDialog = viewModel::dismissApplyDialog,
                    onExplainWithAi = viewModel::explainWeekWithAi,
                    onGenerateAiPlan = viewModel::generateAiImprovementPlan,
                    onDismissAiOutputs = viewModel::dismissAiOutputs,
                    onOpenAiSetup = { navController.navigate(AI_ASSISTANT_ROUTE) },
                    onFeedbackShown = viewModel::consumeFeedback,
                    onErrorShown = viewModel::consumeError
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

    if (showMoreNavSheet) {
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showMoreNavSheet = false },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = com.habitvault.app.presentation.theme.HvRadius.BottomSheet,
                topEnd = com.habitvault.app.presentation.theme.HvRadius.BottomSheet
            )
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(bottom = com.habitvault.app.presentation.theme.HvSpacing.Lg)
            ) {
                com.habitvault.app.presentation.common.SettingsRowItem(
                    iconRes = HabitVaultDestination.SOCIAL.iconResId,
                    title = stringResource(HabitVaultDestination.SOCIAL.labelResId),
                    subtitle = "Accountability & privacy-first controls",
                    onClick = {
                        showMoreNavSheet = false
                        navigateToTab(HabitVaultDestination.SOCIAL.route)
                    }
                )
                com.habitvault.app.presentation.common.SettingsRowItem(
                    iconRes = HabitVaultDestination.SETTINGS.iconResId,
                    title = stringResource(HabitVaultDestination.SETTINGS.labelResId),
                    subtitle = "Account, preferences, backups & Test Centre",
                    onClick = {
                        showMoreNavSheet = false
                        navigateToTab(HabitVaultDestination.SETTINGS.route)
                    }
                )
            }
        }
    }
}
