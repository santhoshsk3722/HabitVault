package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.FinancialInsightsEngine
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringStatus
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoalDraft
import com.habitvault.app.domain.finance.SavingsGoalStatus
import com.habitvault.app.domain.finance.SpendingIntelligenceCalculator
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FinancialIntelligenceTest {

    private lateinit var context: Context
    private lateinit var db: HabitVaultDatabase
    private lateinit var financeRepo: FinanceRepositoryImpl
    private lateinit var habitRepo: HabitRepositoryImpl
    private val today = LocalDate.of(2026, 12, 30)
    private val curMonth = YearMonth.of(2026, 12)
    private val prevMonth = YearMonth.of(2026, 11)
    private val dateProvider = object : CurrentDateProvider {
        override val currentDate: StateFlow<LocalDate> = MutableStateFlow(today)
        override fun refreshNow() = Unit
    }
    private val noOpScheduler = object : HabitReminderScheduler {
        override fun scheduleReminder(habit: Habit) = Unit
        override fun cancelReminder(habitId: Long) = Unit
        override fun rescheduleAll(habits: List<Habit>) = Unit
    }

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.financeDao().insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
        db.habitCategoryDao().insert(HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "slate", sortOrder = 0))
        financeRepo = FinanceRepositoryImpl(db, nowEpochMillis = { 1_767_000_000_000L }, zoneIdProvider = { ZoneOffset.UTC })
        habitRepo = HabitRepositoryImpl(db, nowEpochMillis = { 1_767_000_000_000L })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun edgeCaseCalculationsZeroIncomeOnlyExpenseOnlyAndLargePaiseAmounts() = runTest {
        val cats = financeRepo.observeCategories().first()
        val empty = FinanceAnalyticsCalculator.calculateMonthSummary(curMonth, emptyList(), cats, emptyList())
        assertEquals(0L, empty.incomeMinor)
        assertEquals(0L, empty.netExpenseMinor)
        assertNull(empty.savingsRatePercent)

        val largeMinor = 999_999_999_99L // ₹99.99 Cr
        assertEquals(largeMinor, MoneyFormatter.parseToMinorUnits("999999999.99"))
        assertNull(MoneyFormatter.parseToMinorUnits("0"))
        assertNull(MoneyFormatter.parseToMinorUnits("-5.00"))
    }

    @Test
    fun spendingIntelligenceHandlesMerchantsTrendsFilteringAndMonthComparison() = runTest {
        val cats = financeRepo.observeCategories().first()
        val food = cats.first { it.name == "Food & Dining" }.id
        val shop = cats.first { it.name == "Shopping" }.id

        // Previous month spend = ₹1,000
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 100_000L, "INR", food, "Cafe A", "", "UPI", "", prevMonth.atDay(10)))
        // Current month: ₹1,500 gross - ₹200 refund = ₹1,300 net (+30% vs prev month), plus ₹500 transfer excluded
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 100_000L, "INR", shop, "Mall X", "", "Card", "", curMonth.atDay(5)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.REFUND, 20_000L, "INR", shop, "Mall X", "", "Card", "", curMonth.atDay(6)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 50_000L, "INR", food, "Cafe A", "", "UPI", "", curMonth.atDay(12)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.TRANSFER, 50_000L, "INR", null, "Own Bank", "", "Bank Transfer", "", curMonth.atDay(12)))

        val allTx = financeRepo.observeTransactions().first()
        val report = SpendingIntelligenceCalculator.buildReport(allTx, cats, curMonth.atDay(1), curMonth.atEndOfMonth(), comparisonMonth = curMonth)
        assertEquals(130_000L, report.totalNetExpenseMinor)
        assertEquals(80_000L, report.topMerchants.first { it.merchant == "Mall X" }.netSpendMinor)
        assertEquals(3, report.dailyTrend.size) // Dec 5 (expense), Dec 6 (refund), Dec 12 (expense)
        assertEquals(30, report.monthComparison!!.expenseDeltaPercent)

        val shopOnly = SpendingIntelligenceCalculator.buildReport(allTx, cats, curMonth.atDay(1), curMonth.atEndOfMonth(), categoryFilterId = shop)
        assertEquals(80_000L, shopOnly.totalNetExpenseMinor)
        assertEquals(1, shopOnly.topCategories.size)
    }

    @Test
    fun budgetBoundariesOnePaiseBelowExactAboveAndCopyFromPreviousMonth() = runTest {
        val cats = financeRepo.observeCategories().first()
        val shop = cats.first { it.name == "Shopping" }.id
        financeRepo.upsertBudget(BudgetDraft(prevMonth, shop, 100_000L, "INR", 80, rolloverEnabled = true))

        val copied1 = financeRepo.copyBudgetsFromPreviousMonth(curMonth)
        val copied2 = financeRepo.copyBudgetsFromPreviousMonth(curMonth)
        assertEquals(1, copied1)
        assertEquals(0, copied2) // Idempotent!

        val b = financeRepo.observeBudgets().first().first { it.yearMonth == curMonth }
        assertTrue(b.rolloverEnabled)

        val below = FinanceAnalyticsCalculator.computeBudgetStatus(b, "Shopping", 99_999L)
        assertFalse(below.isExceeded)
        assertEquals(1L, below.remainingMinor)
        assertTrue(below.isAlertTriggered)

        val exact = FinanceAnalyticsCalculator.computeBudgetStatus(b, "Shopping", 100_000L)
        assertFalse(exact.isExceeded)
        assertEquals(0L, exact.remainingMinor)

        val above = FinanceAnalyticsCalculator.computeBudgetStatus(b, "Shopping", 100_001L)
        assertTrue(above.isExceeded)
        assertEquals(1L, above.exceededMinor)
    }

    @Test
    fun savingsGoalsEditPauseCompleteArchiveContributionHistoryAndReverseWork() = runTest {
        val goalId = financeRepo.createSavingsGoal(SavingsGoalDraft("Emergency Fund", "6 months cushion", 100_000L))
        assertTrue(financeRepo.updateSavingsGoal(goalId, SavingsGoalDraft("Emergency V2", "Updated note", 200_000L)))

        val c1 = financeRepo.addManualContribution(goalId, SavingsContributionType.CONTRIBUTION, 40_000L, today.minusDays(10), "Deposit 1")
        // With < 2 contributions, pace estimate must stay null (no fabricated projection!)
        val p1 = FinanceAnalyticsCalculator.calculateGoalProgress(financeRepo.observeSavingsGoals().first(), financeRepo.observeSavingsContributions().first()).first()
        assertNull(p1.estimatedDaysToTarget)

        financeRepo.addManualContribution(goalId, SavingsContributionType.CONTRIBUTION, 60_000L, today, "Deposit 2")
        val p2 = FinanceAnalyticsCalculator.calculateGoalProgress(financeRepo.observeSavingsGoals().first(), financeRepo.observeSavingsContributions().first()).first()
        assertEquals(100_000L, p2.confirmedSavedMinor)
        assertEquals(50, p2.percentComplete)
        assertNotNull(p2.estimatedDaysToTarget) // 10 days for ₹1,000 -> ~10 days left for ₹1,000

        // Edit & reverse contribution
        assertTrue(financeRepo.updateContribution(c1, 20_000L, "Adjusted"))
        assertTrue(financeRepo.reverseContribution(c1))
        val p3 = FinanceAnalyticsCalculator.calculateGoalProgress(financeRepo.observeSavingsGoals().first(), financeRepo.observeSavingsContributions().first()).first()
        assertEquals(60_000L, p3.confirmedSavedMinor)

        assertTrue(financeRepo.setSavingsGoalStatus(goalId, SavingsGoalStatus.PAUSED))
        assertEquals(SavingsGoalStatus.PAUSED, financeRepo.observeSavingsGoals().first().first().status)
        assertTrue(financeRepo.setSavingsGoalStatus(goalId, SavingsGoalStatus.COMPLETED))
        assertEquals(SavingsGoalStatus.COMPLETED, financeRepo.observeSavingsGoals().first().first().status)
        assertTrue(financeRepo.setSavingsGoalStatus(goalId, SavingsGoalStatus.ARCHIVED))
        assertTrue(financeRepo.observeSavingsGoals().first().first().isArchived)
    }

    @Test
    fun recurringOverviewEditOverdueAndBackupV9RoundTripWork() = runTest {
        val cats = financeRepo.observeCategories().first()
        val rent = cats.first { it.name == "Bills & Rent" }.id
        val ruleId = financeRepo.createRecurringRule(
            RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Rent", 1_500_000L, "INR", rent, "Bank Transfer", RecurringFrequency.MONTHLY, 1, today.minusDays(2))
        )
        assertTrue(financeRepo.updateRecurringRule(ruleId, RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Apartment Rent", 1_600_000L, "INR", rent, "Bank Transfer", RecurringFrequency.MONTHLY, 1, today.minusDays(2))))
        val recOv = SpendingIntelligenceCalculator.buildRecurringOverview(financeRepo.observeRecurringRules().first(), today)
        assertEquals(1, recOv.overdueItems.size)
        assertEquals(1_600_000L, recOv.activeMonthlyExpenseMinor)

        // Pause -> not counted in active overdue
        financeRepo.updateRecurringRuleStatus(ruleId, RecurringStatus.PAUSED)
        assertEquals(0, SpendingIntelligenceCalculator.buildRecurringOverview(financeRepo.observeRecurringRules().first(), today).overdueItems.size)

        // Backup v9 preserves new rollover, description & status fields
        financeRepo.upsertBudget(BudgetDraft(curMonth, rent, 2_000_000L, "INR", 80, rolloverEnabled = true))
        val gId = financeRepo.createSavingsGoal(SavingsGoalDraft("Laptop", "Work upgrade", 8_000_000L))
        financeRepo.setSavingsGoalStatus(gId, SavingsGoalStatus.PAUSED)

        val backupManager = LocalBackupManager(context, db, habitRepo, noOpScheduler, dateProvider)
        val json = BackupJsonCodec.encode(backupManager.buildBackupPayload())
        val parsed = BackupJsonCodec.decodeAndValidate(json) as BackupParseResult.Success
        assertTrue(parsed.payload.finance!!.budgets.first().rolloverEnabled)
        assertEquals("Work upgrade", parsed.payload.finance!!.savingsGoals.first().description)
        assertEquals("PAUSED", parsed.payload.finance!!.savingsGoals.first().status)
    }

    @Test
    fun financialInsightsDetectLargeExpenseBudgetAlertAndUpcomingRecurring() = runTest {
        val cats = financeRepo.observeCategories().first()
        val food = cats.first { it.name == "Food & Dining" }.id
        val rent = cats.first { it.name == "Bills & Rent" }.id
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "Tea", "", "UPI", "", curMonth.atDay(1)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "Snacks", "", "UPI", "", curMonth.atDay(2)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "Lunch", "", "UPI", "", curMonth.atDay(3)))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 90_000L, "INR", food, "Big Dinner", "", "Card", "", curMonth.atDay(4)))
        financeRepo.upsertBudget(BudgetDraft(curMonth, food, 100_000L, "INR", 80))
        financeRepo.createRecurringRule(RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Internet", 99_900L, "INR", rent, "UPI", RecurringFrequency.MONTHLY, 1, today.plusDays(3)))

        val insights = FinancialInsightsEngine.generate(
            currentMonth = curMonth,
            today = today,
            transactions = financeRepo.observeTransactions().first(),
            categories = cats,
            budgets = financeRepo.observeBudgets().first(),
            goals = emptyList(),
            recurringRules = financeRepo.observeRecurringRules().first()
        )
        assertTrue(insights.any { it.title.contains("exceeded", ignoreCase = true) })
        assertTrue(insights.any { it.title.contains("large expense", ignoreCase = true) })
        assertTrue(insights.any { it.title.contains("due soon", ignoreCase = true) })
    }
}
