package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.detection.DetectionPreferencesStore
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceTransactionDraft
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
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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
class StabilisationAuditTest {

    private lateinit var context: Context
    private lateinit var db: HabitVaultDatabase
    private lateinit var financeRepo: FinanceRepositoryImpl
    private lateinit var habitRepo: HabitRepositoryImpl
    private val today = LocalDate.of(2026, 12, 30)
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
    fun backupCodecRejectsInvalidBudgetGoalAndContributionPayloads() = runTest {
        val cats = financeRepo.observeCategories().first()
        val shop = cats.first { it.name == "Shopping" }.id
        financeRepo.upsertBudget(BudgetDraft(YearMonth.of(2026, 12), shop, 100_000L))
        val goalId = financeRepo.createSavingsGoal(SavingsGoalDraft(name = "Safe Goal", targetMinor = 500_000L))
        financeRepo.addManualContribution(goalId, SavingsContributionType.CONTRIBUTION, 10_000L, today, "Seed")

        val backupManager = LocalBackupManager(context, db, habitRepo, noOpScheduler, dateProvider)
        val validJson = BackupJsonCodec.encode(backupManager.buildBackupPayload())

        // Negative budget limit must fail validation cleanly.
        val badBudget = JSONObject(validJson).apply {
            getJSONObject("finance").getJSONArray("budgets").getJSONObject(0).put("limitMinor", -100L)
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(badBudget) is BackupParseResult.Failure)

        // Malformed yearMonth must fail validation cleanly.
        val badMonth = JSONObject(validJson).apply {
            getJSONObject("finance").getJSONArray("budgets").getJSONObject(0).put("yearMonth", "2026-99")
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(badMonth) is BackupParseResult.Failure)

        // Zero savings goal target must fail validation cleanly.
        val badGoal = JSONObject(validJson).apply {
            getJSONObject("finance").getJSONArray("savingsGoals").getJSONObject(0).put("targetMinor", 0L)
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(badGoal) is BackupParseResult.Failure)

        // Negative contribution amount must fail validation cleanly.
        val badContrib = JSONObject(validJson).apply {
            getJSONObject("finance").getJSONArray("savingsContributions").getJSONObject(0).put("amountMinor", -500L)
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(badContrib) is BackupParseResult.Failure)

        // Blank savings goal name must fail validation cleanly.
        val blankGoal = JSONObject(validJson).apply {
            getJSONObject("finance").getJSONArray("savingsGoals").getJSONObject(0).put("name", "   ")
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(blankGoal) is BackupParseResult.Failure)

        // Duplicate budget ID must fail validation cleanly.
        val dupBudget = JSONObject(validJson).apply {
            val arr = getJSONObject("finance").getJSONArray("budgets")
            arr.put(JSONObject(arr.getJSONObject(0).toString()))
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(dupBudget) is BackupParseResult.Failure)

        // Duplicate contribution ID must fail validation cleanly.
        val dupContrib = JSONObject(validJson).apply {
            val arr = getJSONObject("finance").getJSONArray("savingsContributions")
            arr.put(JSONObject(arr.getJSONObject(0).toString()))
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(dupContrib) is BackupParseResult.Failure)

        // Negative habit-savings rule amount must fail validation cleanly.
        val badRule = JSONObject(validJson).apply {
            getJSONObject("finance").put(
                "habitSavingsRules",
                org.json.JSONArray().put(
                    JSONObject().apply {
                        put("id", 1L); put("habitId", 1L); put("goalId", goalId)
                        put("amountMinor", -50L)
                    }
                )
            )
        }.toString()
        val habitSeeded = JSONObject(badRule).apply {
            put("habits", org.json.JSONArray().put(
                JSONObject().apply {
                    put("id", 1L); put("name", "H"); put("createdAtEpochMillis", 1L); put("categoryId", 1L)
                    put("frequencyType", "DAILY"); put("weekdaysMask", 127); put("weeklyTargetCount", 7)
                    put("startDateEpochDay", today.toEpochDay())
                }
            ))
        }.toString()
        assertTrue(BackupJsonCodec.decodeAndValidate(habitSeeded) is BackupParseResult.Failure)
    }

    @Test
    fun zeroAndCompletedGoalPaceEstimateReturnsNull() = runTest {
        val gId = financeRepo.createSavingsGoal(SavingsGoalDraft(name = "Zero", targetMinor = 100_000L))
        val emptyProgress = FinanceAnalyticsCalculator.calculateGoalProgress(
            financeRepo.observeSavingsGoals().first(),
            emptyList()
        ).first()
        assertEquals(0L, emptyProgress.confirmedSavedMinor)
        assertNull(emptyProgress.estimatedDaysToTarget)

        financeRepo.addManualContribution(gId, SavingsContributionType.CONTRIBUTION, 100_000L, today.minusDays(5), "Full")
        financeRepo.addManualContribution(gId, SavingsContributionType.CONTRIBUTION, 10_000L, today, "Extra")
        val doneProgress = FinanceAnalyticsCalculator.calculateGoalProgress(
            financeRepo.observeSavingsGoals().first(),
            financeRepo.observeSavingsContributions().first()
        ).first()
        assertEquals(100, doneProgress.percentComplete)
        assertNull(doneProgress.estimatedDaysToTarget)
    }

    @Test
    fun sameDayContributionsDoNotFabricateSingleDayPaceProjection() = runTest {
        val goalId = financeRepo.createSavingsGoal(SavingsGoalDraft(name = "Laptop", targetMinor = 500_000L))
        financeRepo.addManualContribution(goalId, SavingsContributionType.CONTRIBUTION, 50_000L, today, "Deposit 1")
        financeRepo.addManualContribution(goalId, SavingsContributionType.CONTRIBUTION, 50_000L, today, "Deposit 2")

        val progress = FinanceAnalyticsCalculator.calculateGoalProgress(
            financeRepo.observeSavingsGoals().first(),
            financeRepo.observeSavingsContributions().first()
        ).first()
        assertEquals(100_000L, progress.confirmedSavedMinor)
        assertNull("Same-day contributions must not fabricate a 1-day pace projection", progress.estimatedDaysToTarget)
    }

    @Test
    fun repeatedBackupAndRestoreRoundTripsAreIdempotentWithZeroDataLoss() = runTest {
        val cats = financeRepo.observeCategories().first()
        val food = cats.first { it.name == "Food & Dining" }.id
        financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 25_000L, "INR", food, "Stable Cafe", "", "UPI", "", today))
        financeRepo.upsertBudget(BudgetDraft(YearMonth.of(2026, 12), food, 100_000L, rolloverEnabled = true))

        val manager = LocalBackupManager(context, db, habitRepo, noOpScheduler, dateProvider)
        val firstPayload = manager.buildBackupPayload()
        manager.restoreBackup(firstPayload)
        val secondPayload = manager.buildBackupPayload()
        manager.restoreBackup(secondPayload)

        assertEquals(1, financeRepo.observeTransactions().first().size)
        assertEquals("Stable Cafe", financeRepo.observeTransactions().first().first().merchant)
        assertEquals(1, financeRepo.observeBudgets().first().size)
        assertTrue(financeRepo.observeBudgets().first().first().rolloverEnabled)
    }

    @Test
    fun detectionPreferencesPersistAcrossFreshStoreInstance() {
        val store1 = DetectionPreferencesStore(context)
        store1.save(
            DetectionPreferences(
                smsDetectionEnabled = true,
                notificationDetectionEnabled = true,
                isPaused = true,
                lastRealSmsEventEpochMillis = 1_767_000_111_000L,
                lastRealNotificationEventEpochMillis = 1_767_000_222_000L,
                lastRealParsedEpochMillis = 1_767_000_222_000L
            )
        )
        val store2 = DetectionPreferencesStore(context)
        val read = store2.read()
        assertTrue(read.smsDetectionEnabled)
        assertTrue(read.notificationDetectionEnabled)
        assertTrue(read.isPaused)
        assertEquals(1_767_000_111_000L, read.lastRealSmsEventEpochMillis)
        assertEquals(1_767_000_222_000L, read.lastRealNotificationEventEpochMillis)
    }
}
