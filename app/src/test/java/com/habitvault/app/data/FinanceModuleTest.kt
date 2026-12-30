package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.demo.DemoDataManager
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.ContributionStatus
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.HabitSavingsRuleDraft
import com.habitvault.app.domain.finance.HabitSavingsTriggerType
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringScheduleCalculator
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoalDraft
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
class FinanceModuleTest {

    private lateinit var context: Context
    private lateinit var db: HabitVaultDatabase
    private lateinit var financeRepo: FinanceRepositoryImpl
    private lateinit var habitRepo: HabitRepositoryImpl
    private val fixedToday = LocalDate.of(2026, 3, 15)
    private val dateProvider = object : CurrentDateProvider {
        override val currentDate: StateFlow<LocalDate> = MutableStateFlow(fixedToday)
        override fun refreshNow() = Unit
    }
    private val noOpScheduler = object : HabitReminderScheduler {
        override fun scheduleReminder(habit: Habit) = Unit
        override fun cancelReminder(habitId: Long) = Unit
        override fun rescheduleAll(habits: List<Habit>) = Unit
    }

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.financeDao().insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
        db.habitCategoryDao().insert(HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "slate", sortOrder = 0))
        financeRepo = FinanceRepositoryImpl(db, nowEpochMillis = { 1_773_560_000_000L }, zoneIdProvider = { ZoneOffset.UTC })
        habitRepo = HabitRepositoryImpl(db, nowEpochMillis = { 1_773_560_000_000L })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun moneyFormatterParsesExactPaiseAndFormatsIndianGrouping() {
        assertEquals(125050L, MoneyFormatter.parseToMinorUnits("₹1,250.50"))
        assertEquals(50000L, MoneyFormatter.parseToMinorUnits("500"))
        assertNull(MoneyFormatter.parseToMinorUnits("-10"))
        assertNull(MoneyFormatter.parseToMinorUnits("0"))
        assertNull(MoneyFormatter.parseToMinorUnits("10.123"))
        assertEquals("₹1,25,000", MoneyFormatter.format(12_500_000L))
        assertEquals("₹1,250.50", MoneyFormatter.format(125_050L))
    }

    @Test
    fun transferExcludedAndRefundNetsAgainstCategorySpendAndBudget() = runTest {
        val cats = financeRepo.observeCategories().first()
        val salaryCat = cats.first { it.name == "Salary" }.id
        val shopCat = cats.first { it.name == "Shopping" }.id

        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.INCOME, 5_000_000L, "INR", salaryCat, "Employer", "", "Bank Transfer", "", fixedToday))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 400_000L, "INR", shopCat, "Shoes", "", "Card", "", fixedToday))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.REFUND, 100_000L, "INR", shopCat, "Exchange", "", "Card", "", fixedToday))
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.TRANSFER, 2_000_000L, "INR", null, "Self transfer", "", "Bank Transfer", "", fixedToday))
        financeRepo.upsertBudget(BudgetDraft(YearMonth.of(2026, 3), shopCat, 350_000L, "INR", 80))

        val summary = FinanceAnalyticsCalculator.calculateMonthSummary(
            YearMonth.of(2026, 3),
            financeRepo.observeTransactions().first(),
            cats,
            financeRepo.observeBudgets().first()
        )
        assertEquals(5_000_000L, summary.incomeMinor)
        assertEquals(300_000L, summary.netExpenseMinor)
        assertEquals(2_000_000L, summary.transferMinor)
        assertEquals(4_700_000L, summary.netCashflowMinor)
        assertEquals(94, summary.savingsRatePercent)
        val shopBudget = summary.categoryBudgetStatuses.first()
        assertEquals(300_000L, shopBudget.spentMinor)
        assertEquals(50_000L, shopBudget.remainingMinor)
        assertTrue(shopBudget.isAlertTriggered)
    }

    @Test
    fun recurringMonthEndClampingAndDuplicatePreventionWork() = runTest {
        val nextFeb = RecurringScheduleCalculator.nextOccurrenceAfter(
            LocalDate.of(2026, 1, 31),
            LocalDate.of(2026, 1, 31),
            RecurringFrequency.MONTHLY,
            1
        )
        assertEquals(LocalDate.of(2026, 2, 28), nextFeb)
        val nextMar = RecurringScheduleCalculator.nextOccurrenceAfter(
            nextFeb,
            LocalDate.of(2026, 1, 31),
            RecurringFrequency.MONTHLY,
            1
        )
        assertEquals(LocalDate.of(2026, 3, 31), nextMar)

        val leapFeb = RecurringScheduleCalculator.nextOccurrenceAfter(
            LocalDate.of(2028, 1, 31),
            LocalDate.of(2028, 1, 31),
            RecurringFrequency.MONTHLY,
            1
        )
        assertEquals(LocalDate.of(2028, 2, 29), leapFeb)

        val cats = financeRepo.observeCategories().first()
        val rentCat = cats.first { it.name == "Bills & Rent" }.id
        financeRepo.createRecurringRule(
            RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Rent", 1_500_000L, "INR", rentCat, "Bank Transfer", RecurringFrequency.MONTHLY, 1, LocalDate.of(2026, 1, 1))
        )
        val firstPass = financeRepo.processDueRecurringRules(fixedToday)
        val secondPass = financeRepo.processDueRecurringRules(fixedToday)
        assertEquals(3, firstPass) // Jan, Feb, Mar
        assertEquals(0, secondPass) // Idempotent!
        assertEquals(3, financeRepo.observeTransactions().first().size)
    }

    @Test
    fun habitSavingsRulesRespectPendingVsAutoCreditAndIdempotency() = runTest {
        val habitId = db.habitDao().insert(
            HabitEntity(
                name = "Workout", description = "", isArchived = false,
                createdAtEpochMillis = 100L, categoryId = 1L, iconKey = "flame", colorKey = "emerald",
                frequencyType = "DAILY", weekdaysMask = 127, weeklyTargetCount = 7,
                reminderMinutesOfDay = null, startDateEpochDay = fixedToday.minusDays(5).toEpochDay()
            )
        )
        db.habitCompletionLogDao().insertIgnoreDuplicate(
            HabitCompletionLogEntity(habitId = habitId, dateEpochDay = fixedToday.toEpochDay(), completedAtEpochMillis = 200L)
        )
        val goalId = financeRepo.createSavingsGoal(SavingsGoalDraft(name = "Emergency", targetMinor = 1_000_000L))
        financeRepo.createHabitSavingsRule(HabitSavingsRuleDraft(habitId, goalId, HabitSavingsTriggerType.DAILY_COMPLETION, 5_000L, requiresConfirmation = true))
        financeRepo.createHabitSavingsRule(HabitSavingsRuleDraft(habitId, goalId, HabitSavingsTriggerType.DAILY_COMPLETION, 2_500L, requiresConfirmation = false))

        assertEquals(2, financeRepo.evaluateHabitSavingsRules(habitId, fixedToday))
        assertEquals(0, financeRepo.evaluateHabitSavingsRules(habitId, fixedToday)) // Unique index dedup

        val contribs = financeRepo.observeSavingsContributions().first()
        assertEquals(1, contribs.count { it.status == ContributionStatus.PENDING && it.amountMinor == 5_000L })
        assertEquals(1, contribs.count { it.status == ContributionStatus.CONFIRMED && it.amountMinor == 2_500L })

        val pendingId = contribs.first { it.status == ContributionStatus.PENDING }.id
        assertTrue(financeRepo.confirmPendingReward(pendingId))
        val progress = FinanceAnalyticsCalculator.calculateGoalProgress(
            financeRepo.observeSavingsGoals().first(),
            financeRepo.observeSavingsContributions().first()
        ).first()
        assertEquals(7_500L, progress.confirmedSavedMinor)
        assertEquals(7_500L, progress.habitRewardMinor)
    }

    @Test
    fun backupV7RoundTripExcludesDemoDataAndDemoRemoveCleansFinanceRows() = runTest {
        val cats = financeRepo.observeCategories().first()
        val foodCat = cats.first { it.name == "Food & Dining" }.id
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 45_000L, "INR", foodCat, "Genuine Cafe", "", "UPI", "", fixedToday))
        financeRepo.createSavingsGoal(SavingsGoalDraft(name = "Real Goal", targetMinor = 500_000L))

        val demoManager = DemoDataManager(db, dateProvider)
        val loaded = demoManager.loadDemoData()
        assertTrue(loaded.status.demoTransactionCount > 0)
        assertTrue(loaded.status.demoSavingsGoalCount > 0)

        val backupManager = LocalBackupManager(context, db, habitRepo, noOpScheduler, dateProvider)
        val payload = backupManager.buildBackupPayload()
        assertNotNull(payload.finance)
        assertEquals(1, payload.finance!!.transactions.size)
        assertEquals("Genuine Cafe", payload.finance!!.transactions.first().merchant)

        val json = BackupJsonCodec.encode(payload)
        val parsed = BackupJsonCodec.decodeAndValidate(json)
        assertTrue(parsed is BackupParseResult.Success)
        val restoredPayload = (parsed as BackupParseResult.Success).payload
        assertEquals(1, restoredPayload.finance!!.transactions.size)

        // Legacy backup without "finance" key still validates cleanly!
        val legacyJson = org.json.JSONObject(json).apply { remove("finance") }.toString()
        val legacyParsed = BackupJsonCodec.decodeAndValidate(legacyJson)
        assertTrue(legacyParsed is BackupParseResult.Success)
        assertNull((legacyParsed as BackupParseResult.Success).payload.finance)

        demoManager.removeDemoData()
        assertEquals(0, db.financeDao().countDemoTransactions())
        assertEquals(0, db.financeDao().countDemoSavingsGoals())
        assertEquals(1, db.financeDao().getGenuineTransactions().size)
    }
}
