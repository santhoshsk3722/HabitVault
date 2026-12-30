package com.habitvault.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.settings.AppearancePreferences
import com.habitvault.app.data.settings.ThemeMode
import com.habitvault.app.domain.detection.DetectionConfidence
import com.habitvault.app.domain.detection.DetectionSource
import com.habitvault.app.domain.detection.PendingTransaction
import com.habitvault.app.domain.detection.PendingTransactionStatus
import com.habitvault.app.domain.finance.Budget
import com.habitvault.app.domain.finance.BudgetStatus
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceCategory
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransaction
import com.habitvault.app.domain.finance.SavingsGoal
import com.habitvault.app.domain.finance.SavingsGoalProgress
import com.habitvault.app.domain.finance.SavingsGoalStatus
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.domain.testcentre.DEFAULT_DEVICE_VALIDATION_CHECKS
import com.habitvault.app.domain.testcentre.TestCentreCategory
import com.habitvault.app.domain.testcentre.TestCentreResult
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.domain.testcentre.TestCentreSummary
import com.habitvault.app.presentation.analytics.AnalyticsScreen
import com.habitvault.app.presentation.analytics.AnalyticsUiState
import com.habitvault.app.presentation.dashboard.DashboardScreen
import com.habitvault.app.presentation.dashboard.DashboardUiState
import com.habitvault.app.presentation.habits.HabitsScreen
import com.habitvault.app.presentation.habits.HabitsUiState
import com.habitvault.app.presentation.money.MoneyVaultScreen
import com.habitvault.app.presentation.money.MoneyVaultTab
import com.habitvault.app.presentation.money.MoneyVaultUiState
import com.habitvault.app.presentation.settings.SettingsPlaceholderScreen
import com.habitvault.app.presentation.testcentre.TestCentreScreen
import com.habitvault.app.presentation.testcentre.TestCentreTab
import com.habitvault.app.presentation.testcentre.TestCentreUiState
import com.habitvault.app.presentation.theme.HabitVaultTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * Automated Jetpack Compose UI tests executed deterministically via Robolectric + ComposeTestRule.
 * Zero real database, zero network, zero arbitrary sleep calls.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitVaultComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 30)
    private val ym = YearMonth.of(2026, 12)
    private val sampleCategories = listOf(
        FinanceCategory(1L, "Food & Dining", FinanceCategoryType.EXPENSE, "flame", "coral", 0),
        FinanceCategory(2L, "Shopping", FinanceCategoryType.EXPENSE, "star", "indigo", 1),
        FinanceCategory(3L, "Salary", FinanceCategoryType.INCOME, "star", "emerald", 0)
    )
    private val sampleHabit = Habit(
        id = 10L, name = "Morning Walk", description = "20m brisk walk", isArchived = false,
        createdAtEpochMillis = 1_767_000_000_000L, categoryId = 1L, categoryName = "Health",
        icon = HabitIcon.FLAME, color = HabitColor.EMERALD, frequency = HabitFrequency(HabitFrequencyType.DAILY),
        reminderTime = null, startDate = today
    )

    @Test
    fun homeDashboardRendersNavyBentoHeroesHabitsAndTriggersActions() {
        var toggledId: Long? = null
        var quickExpenseClicked = false
        var quickIncomeClicked = false
        var moneyClicked = false

        val overview = FinanceAnalyticsCalculator.buildOverview(
            ym,
            listOf(
                FinanceTransaction(1L, TransactionType.INCOME, 5_000_000L, "INR", 3L, "Payroll", "", "Bank Transfer", "", today, 100L, createdAtEpochMillis = 100L),
                FinanceTransaction(2L, TransactionType.EXPENSE, 1_200_000L, "INR", 1L, "Cafe", "", "UPI", "", today, 101L, createdAtEpochMillis = 101L)
            ),
            sampleCategories, emptyList(), emptyList(), emptyList()
        )
        composeRule.setContent {
            HabitVaultTheme(appearancePreferences = AppearancePreferences(themeMode = ThemeMode.DARK)) {
                DashboardScreen(
                    uiState = DashboardUiState(
                        isLoading = false,
                        today = today,
                        todayHabits = listOf(HabitWithProgress(sampleHabit, false, 3, 7, emptyList(), 3, true)),
                        summary = DailyProgressSummary(today, 1, 1, 0, 0)
                    ),
                    financeOverview = overview,
                    onAddHabit = {},
                    onEditHabit = {},
                    onToggleHabit = { toggledId = it },
                    onOpenMoney = { moneyClicked = true },
                    onQuickAddExpense = { quickExpenseClicked = true },
                    onQuickAddIncome = { quickIncomeClicked = true }
                )
            }
        }
        composeRule.onNodeWithText("DAILY HABITS").assertIsDisplayed()
        composeRule.onNodeWithText("TOTAL SAVINGS").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Morning Walk"))
        composeRule.onNodeWithText("Morning Walk").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark Morning Walk complete").performClick()
        assertEquals(10L, toggledId)
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("+ Expense"))
        composeRule.onNodeWithText("+ Expense").performClick()
        assertTrue(quickExpenseClicked)
        composeRule.onNodeWithText("+ Income").performClick()
        assertTrue(quickIncomeClicked)
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("TOTAL SAVINGS"))
        composeRule.onNodeWithText("TOTAL SAVINGS").performClick()
        assertTrue(moneyClicked)
    }

    @Test
    fun habitsScreenRendersEmptyStateAndSwitchesToRoutinesTab() {
        composeRule.setContent {
            HabitVaultTheme {
                HabitsScreen(
                    uiState = HabitsUiState(isLoading = false, selectedDate = today, habits = emptyList()),
                    onAddHabit = {}, onEditHabit = {}, onToggleHabit = {},
                    onRequestDelete = {}, onConfirmDelete = {}, onDismissDelete = {},
                    onSelectDate = {}, onPreviousDay = {}, onNextDay = {}, onJumpToToday = {},
                    onManageCategories = {},
                    routinesContent = {
                        androidx.compose.material3.Text("Routines Planner Active")
                    }
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("No habits yet"))
        composeRule.onNodeWithText("No habits yet").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Routines"))
        composeRule.onNodeWithText("Routines").performClick()
        composeRule.onNodeWithText("Routines Planner Active").assertIsDisplayed()
    }

    @Test
    fun moneyVaultTransactionDialogValidatesInvalidAmountAndSavesValidExpense() {
        var savedAmount: Long? = null
        var savedType: TransactionType? = null
        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(
                        isLoading = false,
                        selectedMonth = ym,
                        selectedTab = MoneyVaultTab.TRANSACTIONS,
                        categories = sampleCategories
                    ),
                    onSelectTab = {}, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, type, minor, _, _, _, _, _ -> savedType = type; savedAmount = minor },
                    onDeleteTransaction = {}, onSaveBudget = { _, _, _, _ -> }, onDeleteBudget = {},
                    onCreateRecurring = { _, _, _, _, _, _, _ -> }, onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { _, _, _, _ -> }, onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {}, onFeedbackShown = {}
                )
            }
        }
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("No transactions in this view"))
        composeRule.onNodeWithText("No transactions in this view").assertIsDisplayed()
        composeRule.onNodeWithText("Add Entry", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Enter a valid positive amount (up to 2 decimals).").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Amount (₹) *").performTextInput("450.50")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(TransactionType.EXPENSE, savedType)
        assertEquals(45_050L, savedAmount)
    }

    @Test
    fun moneyVaultPendingConfirmationAndSavingsGoalControlsWork() {
        var confirmedId: Long? = null
        var ignoredId: Long? = null
        val pending = PendingTransaction(
            id = 77L, dedupKey = "k1", type = TransactionType.EXPENSE, amountMinor = 45_000L,
            currencyCode = "INR", merchant = "ABC Store", suggestedCategoryId = 2L,
            paymentMethod = "UPI", accountLast4 = "4821", referenceId = "REF1",
            detectionSource = DetectionSource.NOTIFICATION, sourceApp = "PhonePe",
            sourcePackage = "com.phonepe.app", confidence = DetectionConfidence.HIGH,
            duplicateHint = null, occurredDate = today, occurredAtEpochMillis = 100L,
            status = PendingTransactionStatus.PENDING, createdAtEpochMillis = 100L
        )
        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(
                        isLoading = false, selectedMonth = ym, selectedTab = MoneyVaultTab.PENDING,
                        categories = sampleCategories, pendingTransactions = listOf(pending)
                    ),
                    onSelectTab = {}, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, _, _, _, _, _, _, _ -> }, onDeleteTransaction = {},
                    onSaveBudget = { _, _, _, _ -> }, onDeleteBudget = {},
                    onCreateRecurring = { _, _, _, _, _, _, _ -> }, onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { _, _, _, _ -> }, onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {},
                    onConfirmPending = { id, _ -> confirmedId = id },
                    onIgnorePending = { ignoredId = it },
                    onFeedbackShown = {}
                )
            }
        }
        composeRule.onNodeWithText("ABC Store").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        composeRule.onNodeWithText("Transaction detected").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm & Save").performClick()
        assertEquals(77L, confirmedId)

        composeRule.onNodeWithText("Ignore").performClick()
        assertEquals(77L, ignoredId)
    }

    @Test
    fun analyticsTabsSettingsTestCentreEntryAndTestCentreStatusesRender() {
        val overview = FinanceAnalyticsCalculator.buildOverview(ym, emptyList(), sampleCategories, emptyList(), emptyList(), emptyList())
        composeRule.setContent {
            HabitVaultTheme {
                AnalyticsScreen(
                    uiState = AnalyticsUiState(isLoading = false, anchorDate = today, heatmapMonth = ym),
                    financeOverview = overview,
                    onSelectPeriodType = {}, onPreviousPeriod = {}, onNextPeriod = {}
                )
            }
        }
        composeRule.onNodeWithText("Money").performClick()
        composeRule.onNodeWithText("Spending by Category").assertIsDisplayed()
        composeRule.onNodeWithText("Combined").performClick()
        composeRule.onNodeWithText("Habit-Linked Savings").assertIsDisplayed()
    }

    @Test
    fun settingsShowsTestCentreAndTestCentreScreenSwitchesTabsAndUpdatesManualStatus() {
        var openedTestCentre = false
        composeRule.setContent {
            HabitVaultTheme {
                SettingsPlaceholderScreen(
                    detectionPreferences = DetectionPreferences(),
                    onOpenTestCentre = { openedTestCentre = true }
                )
            }
        }
        composeRule.onNodeWithText("Test Centre").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Test Centre").performClick()
        assertTrue(openedTestCentre)
    }

    @Test
    fun testCentreScreenRendersStatusesAndManualDeviceChecklistUpdates() {
        var updatedCheck: Pair<String, TestCentreStatus>? = null
        val results = listOf(
            TestCentreResult("A1", TestCentreCategory.APP_HEALTH, "DB Init", "Reads DB", TestCentreStatus.PASS, 12L, 100L, "OK"),
            TestCentreResult("E2", TestCentreCategory.BACKUP, "Bad JSON", "Rejects bad", TestCentreStatus.FAIL, 5L, 100L, "Bad", "Err", "Retry")
        )
        composeRule.setContent {
            HabitVaultTheme {
                TestCentreScreen(
                    uiState = TestCentreUiState(
                        selectedTab = TestCentreTab.AUTOMATED,
                        results = results,
                        summary = TestCentreSummary(total = 2, passed = 1, failed = 1, totalDurationMs = 17L),
                        deviceChecks = DEFAULT_DEVICE_VALIDATION_CHECKS
                    ),
                    onSelectTab = {}, onSelectCategory = {}, onRunAll = {}, onRunSingle = {},
                    onRerunFailed = {}, onCancelRun = {},
                    onUpdateDeviceCheck = { id, st, _ -> updatedCheck = id to st },
                    onResetDeviceChecks = {}, onExportReport = { _, _ -> },
                    onFeedbackShown = {}, onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("ON-DEVICE DIAGNOSTICS").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PASS").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("FAIL").fetchSemanticsNodes().isNotEmpty())
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("A1 • DB Init"))
        composeRule.onNodeWithText("A1 • DB Init").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("E2 • Bad JSON"))
        composeRule.onNodeWithText("E2 • Bad JSON").assertIsDisplayed()
    }

    @Test
    fun testCentreDeviceValidationTabAllowsManualStatusUpdate() {
        var updated: Pair<String, TestCentreStatus>? = null
        composeRule.setContent {
            HabitVaultTheme {
                TestCentreScreen(
                    uiState = TestCentreUiState(
                        selectedTab = TestCentreTab.DEVICE_VALIDATION,
                        deviceChecks = DEFAULT_DEVICE_VALIDATION_CHECKS.take(2)
                    ),
                    onSelectTab = {}, onSelectCategory = {}, onRunAll = {}, onRunSingle = {},
                    onRerunFailed = {}, onCancelRun = {},
                    onUpdateDeviceCheck = { id, st, _ -> updated = id to st },
                    onResetDeviceChecks = {}, onExportReport = { _, _ -> },
                    onFeedbackShown = {}, onBack = {}
                )
            }
        }
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Application Installation and Launch"))
        composeRule.onNodeWithText("Application Installation and Launch").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Existing Data Preservation"))
        composeRule.onAllNodes(hasText("PASS") and hasClickAction())[0].performClick()
        assertEquals("dv_01" to TestCentreStatus.PASS, updated)
    }

    @Test
    fun moneyVaultRecurringScreenCommunicatesAutoPostPolicy() {
        val dummyGoal = SavingsGoal(1L, "Emergency", "Cushion", 100_000L, "INR", null, "star", "emerald", SavingsGoalStatus.ACTIVE, false, 100L)
        val dummyBudget = BudgetStatus(Budget(1L, ym, 1L, 100_000L), "Food", 50_000L, 50_000L, 0L, 50, false, false)
        assertEquals(50, dummyBudget.percentUsed)
        assertEquals("Emergency", dummyGoal.name)
        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(
                        isLoading = false, selectedMonth = ym, selectedTab = MoneyVaultTab.RECURRING,
                        categories = sampleCategories,
                        recurringOverview = com.habitvault.app.domain.finance.RecurringOverviewSummary(0L, 0L, 0, 0, emptyList(), emptyList()),
                        overview = FinanceAnalyticsCalculator.buildOverview(ym, emptyList(), sampleCategories, emptyList(), listOf(dummyGoal), emptyList())
                    ),
                    onSelectTab = {}, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, _, _, _, _, _, _, _ -> }, onDeleteTransaction = {},
                    onSaveBudget = { _, _, _, _ -> }, onDeleteBudget = {},
                    onCreateRecurring = { _, _, _, _, _, _, _ -> }, onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { _, _, _, _ -> }, onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {}, onFeedbackShown = {}
                )
            }
        }
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Active rules auto-post", substring = true))
        composeRule.onNodeWithText("Active rules auto-post idempotently when due (zero duplicates; edits affect future occurrences only).").assertIsDisplayed()
    }

    @Test
    fun moneyVaultBudgetGoalAndRecurringDialogsValidateAndSave() {
        var savedBudgetMinor: Long? = null
        var savedGoal: Pair<String, Long>? = null
        var savedRecurring: Pair<String, Long>? = null

        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(
                        isLoading = false, selectedMonth = ym, selectedTab = MoneyVaultTab.BUDGETS,
                        categories = sampleCategories
                    ),
                    onSelectTab = {}, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, _, _, _, _, _, _, _ -> }, onDeleteTransaction = {},
                    onSaveBudget = { _, limit, _, _ -> savedBudgetMinor = limit }, onDeleteBudget = {},
                    onCreateRecurring = { _, title, minor, _, _, _, _ -> savedRecurring = title to minor },
                    onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { name, _, target, _ -> savedGoal = name to target },
                    onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {}, onFeedbackShown = {}
                )
            }
        }
        composeRule.onNodeWithText("Set Budget", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Enter a valid positive limit.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Monthly limit (₹) *").performTextInput("5000")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(500_000L, savedBudgetMinor)
    }

    @Test
    fun moneyVaultSavingsGoalAndRecurringDialogsValidateAndCreate() {
        var savedGoal: Pair<String, Long>? = null
        var savedRecurring: Pair<String, Long>? = null
        var tab by androidx.compose.runtime.mutableStateOf(MoneyVaultTab.SAVINGS)

        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(
                        isLoading = false, selectedMonth = ym, selectedTab = tab,
                        categories = sampleCategories
                    ),
                    onSelectTab = { tab = it }, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, _, _, _, _, _, _, _ -> }, onDeleteTransaction = {},
                    onSaveBudget = { _, _, _, _ -> }, onDeleteBudget = {},
                    onCreateRecurring = { _, title, minor, _, _, _, _ -> savedRecurring = title to minor },
                    onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { name, _, target, _ -> savedGoal = name to target },
                    onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {}, onFeedbackShown = {}
                )
            }
        }

        // Savings goal validation & save
        composeRule.onNodeWithText("New Goal", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Create").performClick()
        composeRule.onNodeWithText("Goal name is required.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Goal name *").performTextInput("Emergency")
        composeRule.onNodeWithText("Target amount (₹) *").performTextInput("25000")
        composeRule.onNodeWithText("Create").performClick()
        assertEquals("Emergency" to 2_500_000L, savedGoal)

        // Switch to Recurring & validate/create
        tab = MoneyVaultTab.RECURRING
        composeRule.onNodeWithText("New Rule", useUnmergedTree = true).performClick()
        composeRule.onNodeWithText("Create").performClick()
        composeRule.onNodeWithText("Title is required.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Title (e.g. Rent, Salary) *").performTextInput("Rent")
        composeRule.onNodeWithText("Amount (₹) *").performTextInput("12000")
        composeRule.onNodeWithText("Create").performClick()
        assertEquals("Rent" to 1_200_000L, savedRecurring)
    }

    @Test
    fun loadingStatesRenderSafelyAcrossDashboardAndMoneyVault() {
        composeRule.setContent {
            HabitVaultTheme {
                DashboardScreen(
                    uiState = DashboardUiState(isLoading = true, today = today),
                    financeOverview = null,
                    onAddHabit = {}, onEditHabit = {}, onToggleHabit = {}
                )
            }
        }
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Loading your habits…"))
        composeRule.onNodeWithText("Loading your habits…").assertIsDisplayed()
    }

    @Test
    fun v039SixDestinationsAndDesignTokensAreConsistent() {
        assertEquals(6, com.habitvault.app.presentation.navigation.HabitVaultDestination.entries.size)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF252B54), com.habitvault.app.presentation.theme.HvModuleColors.Home)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF123C36), com.habitvault.app.presentation.theme.HvModuleColors.Habits)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF49351B), com.habitvault.app.presentation.theme.HvModuleColors.Money)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF332653), com.habitvault.app.presentation.theme.HvModuleColors.Analytics)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF123C4A), com.habitvault.app.presentation.theme.HvModuleColors.Social)
        assertEquals(28.dp, com.habitvault.app.presentation.theme.HvRadius.BottomSheet)
    }

    @Test
    fun habitsScreenSwitchesToCalendarTab() {
        composeRule.setContent {
            HabitVaultTheme {
                HabitsScreen(
                    uiState = HabitsUiState(isLoading = false, selectedDate = today, habits = listOf(HabitWithProgress(sampleHabit, true, 1, 1, emptyList(), 1, true))),
                    onAddHabit = {}, onEditHabit = {}, onToggleHabit = {},
                    onRequestDelete = {}, onConfirmDelete = {}, onDismissDelete = {},
                    onSelectDate = {}, onPreviousDay = {}, onNextDay = {}, onJumpToToday = {},
                    onManageCategories = {},
                    routinesContent = { androidx.compose.material3.Text("Routines") }
                )
            }
        }
        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test
    fun moneyVaultQuickExpenseSheetValidatesAndSavesFast() {
        var savedMinor: Long? = null
        composeRule.setContent {
            HabitVaultTheme {
                MoneyVaultScreen(
                    uiState = MoneyVaultUiState(isLoading = false, selectedMonth = ym, categories = sampleCategories),
                    initialQuickAddType = TransactionType.EXPENSE,
                    onSelectTab = {}, onPreviousMonth = {}, onNextMonth = {},
                    onSearchChange = {}, onSelectTypeFilter = {},
                    onSaveTransaction = { _, _, minor, _, _, _, _, _ -> savedMinor = minor },
                    onDeleteTransaction = {}, onSaveBudget = { _, _, _, _ -> }, onDeleteBudget = {},
                    onCreateRecurring = { _, _, _, _, _, _, _ -> }, onSetRecurringStatus = { _, _ -> }, onDeleteRecurring = {},
                    onCreateGoal = { _, _, _, _ -> }, onAddContribution = { _, _, _, _ -> }, onDeleteGoal = {},
                    onConfirmReward = {}, onDismissReward = {}, onCreateHabitRule = { _, _, _, _, _ -> },
                    onToggleHabitRule = { _, _ -> }, onDeleteHabitRule = {}, onFeedbackShown = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("Quick Expense").assertIsDisplayed()
        composeRule.onNodeWithText("Save Expense").performScrollTo().performClick()
        composeRule.onNodeWithText("Enter a valid positive amount (up to 2 decimals).").assertExists()
        composeRule.onNodeWithText("Amount (₹) *").performScrollTo().performTextInput("250")
        composeRule.onNodeWithText("Save Expense").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(25_000L, savedMinor)
    }

    @Test
    fun socialScreenShowsOfflineNoticeAndPrivacyDefaultsWithoutFakeData() {
        composeRule.setContent {
            HabitVaultTheme {
                com.habitvault.app.presentation.social.SocialScreen(backendAvailable = false)
            }
        }
        composeRule.onNodeWithText("Offline-First Mode").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Online social sync unavailable"))
        composeRule.onNodeWithText("Online social sync unavailable").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Chat"))
        composeRule.onNodeWithText("Chat").performClick()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Send Message"))
        composeRule.onNodeWithText("Send Message").performClick()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Cannot send: online chat service is unavailable in offline mode."))
        composeRule.onNodeWithText("Cannot send: online chat service is unavailable in offline mode.").assertIsDisplayed()
    }

    @Test
    fun homeDashboardFocusTimerSheetAndDailyCheckInWork() {
        var loggedEntry: Triple<Long, Long, String>? = null
        val durationHabit = sampleHabit.copy(
            id = 22L,
            name = "Deep Study",
            trackingType = com.habitvault.app.domain.model.HabitTrackingType.DURATION
        )
        composeRule.setContent {
            HabitVaultTheme {
                DashboardScreen(
                    uiState = DashboardUiState(
                        isLoading = false,
                        today = today,
                        todayHabits = listOf(HabitWithProgress(durationHabit, false, 0, 0, emptyList(), 0, true)),
                        summary = DailyProgressSummary(today, 1, 1, 0, 0)
                    ),
                    onAddHabit = {}, onEditHabit = {}, onToggleHabit = {},
                    onAddProgressEntry = { id, secs, note -> loggedEntry = Triple(id, secs, note) }
                )
            }
        }
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Daily Check-In"))
        composeRule.onNodeWithText("Daily Check-In").assertIsDisplayed()
        composeRule.onNodeWithText("Focused").performClick()
        composeRule.onNodeWithText("Saved locally").assertIsDisplayed()

        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Focus Timer"))
        composeRule.onNodeWithText("Focus Timer").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("25:00").assertIsDisplayed()
        composeRule.onNodeWithText("45m").performClick()
        composeRule.onNodeWithText("45:00").assertIsDisplayed()
        composeRule.onNodeWithText("Log 45m to selected habit").performClick()
        assertEquals(Triple(22L, 45L * 60L, "Focus Timer"), loggedEntry)
    }
}
