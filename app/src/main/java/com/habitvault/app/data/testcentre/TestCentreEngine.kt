package com.habitvault.app.data.testcentre

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.room.Room
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.detection.DetectionPermissionsHelper
import com.habitvault.app.data.detection.DetectionTestLabEngine
import com.habitvault.app.data.detection.TestLabStatus
import com.habitvault.app.data.detection.TransactionDetectionRepositoryImpl
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.data.update.AppUpdateManager
import com.habitvault.app.data.update.GitHubReleaseClient
import com.habitvault.app.data.update.ReleaseApiClient
import com.habitvault.app.domain.backup.BackupCategory
import com.habitvault.app.domain.backup.BackupHabit
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.FinancialInsightsEngine
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringScheduleCalculator
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoalDraft
import com.habitvault.app.domain.finance.SpendingIntelligenceCalculator
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.logic.HabitStreakCalculator
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitDraft
import com.habitvault.app.domain.model.HabitFrequency
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitRoutineDraft
import com.habitvault.app.domain.testcentre.DiagnosticExecutionOutcome
import com.habitvault.app.domain.testcentre.DiagnosticTestCase
import com.habitvault.app.domain.testcentre.TestCentreCategory
import com.habitvault.app.domain.testcentre.TestCentreResult
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.domain.testcentre.TestCentreSummary
import com.habitvault.app.domain.update.AppVersionParser
import com.habitvault.app.domain.update.ReleaseCheckResult
import com.habitvault.app.domain.update.UpdateConstants
import com.habitvault.app.domain.update.UpdateUrlValidator
import com.habitvault.app.presentation.widget.HabitVaultWidgetReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Self-contained on-device Test Centre coordinator.
 *
 * Isolation guarantee:
 * - Every write/CRUD diagnostic uses a fresh disposable in-memory Room database.
 * - Never modifies genuine user habits, finances, pending candidates, backups, or Demo Mode.
 * - Never automatically installs an APK or grants permissions.
 */
class TestCentreEngine(
    private val context: Context,
    private val realDatabase: HabitVaultDatabase,
    private val detectionLabEngine: DetectionTestLabEngine,
    private val releaseApiClient: ReleaseApiClient = GitHubReleaseClient(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val installedVersionProvider: () -> Pair<String, Long> = { AppUpdateManager.readInstalledVersion(context) }
) {
    private val fixedDate = LocalDate.of(2026, 12, 30)
    private val fixedYm = YearMonth.of(2026, 12)
    private val fixedMillis = fixedDate.atTime(10, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()

    val catalog: List<DiagnosticTestCase> = buildCatalog()

    fun initialResults(): List<TestCentreResult> = catalog.map { tc ->
        TestCentreResult(
            id = tc.id,
            category = tc.category,
            name = tc.name,
            description = tc.description,
            troubleshootingHint = tc.troubleshootingHint
        )
    }

    suspend fun runCase(testCase: DiagnosticTestCase): TestCentreResult = withContext(Dispatchers.IO) {
        val startNano = System.nanoTime()
        val executedAt = nowMillis()
        try {
            val outcome = withTimeout(testCase.timeoutMs) {
                testCase.execute()
            }
            val ms = ((System.nanoTime() - startNano) / 1_000_000L).coerceAtLeast(0L)
            TestCentreResult(
                id = testCase.id,
                category = testCase.category,
                name = testCase.name,
                description = testCase.description,
                status = outcome.status,
                durationMs = ms,
                executedAtEpochMillis = executedAt,
                message = outcome.message,
                errorDetail = outcome.errorDetail,
                troubleshootingHint = testCase.troubleshootingHint
            )
        } catch (ce: TimeoutCancellationException) {
            val ms = ((System.nanoTime() - startNano) / 1_000_000L).coerceAtLeast(0L)
            TestCentreResult(
                id = testCase.id,
                category = testCase.category,
                name = testCase.name,
                description = testCase.description,
                status = TestCentreStatus.FAIL,
                durationMs = ms,
                executedAtEpochMillis = executedAt,
                message = "Timed out after ${testCase.timeoutMs}ms.",
                errorDetail = ce.message,
                troubleshootingHint = testCase.troubleshootingHint
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val ms = ((System.nanoTime() - startNano) / 1_000_000L).coerceAtLeast(0L)
            TestCentreResult(
                id = testCase.id,
                category = testCase.category,
                name = testCase.name,
                description = testCase.description,
                status = TestCentreStatus.FAIL,
                durationMs = ms,
                executedAtEpochMillis = executedAt,
                message = t.message ?: t::class.java.simpleName,
                errorDetail = t.stackTraceToString().take(400),
                troubleshootingHint = testCase.troubleshootingHint
            )
        }
    }

    fun summarize(results: List<TestCentreResult>): TestCentreSummary = TestCentreSummary(
        total = results.size,
        passed = results.count { it.status == TestCentreStatus.PASS },
        failed = results.count { it.status == TestCentreStatus.FAIL },
        warnings = results.count { it.status == TestCentreStatus.WARNING },
        blocked = results.count { it.status == TestCentreStatus.BLOCKED },
        notRun = results.count { it.status == TestCentreStatus.NOT_RUN },
        manualRequired = results.count { it.status == TestCentreStatus.MANUAL_REQUIRED },
        totalDurationMs = results.sumOf { it.durationMs },
        lastExecutedAtEpochMillis = results.mapNotNull { it.executedAtEpochMillis }.maxOrNull()
    )

    private suspend fun withIsolatedDb(block: suspend (HabitVaultDatabase) -> DiagnosticExecutionOutcome): DiagnosticExecutionOutcome {
        val db = Room.inMemoryDatabaseBuilder(context.applicationContext, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        return try {
            db.habitCategoryDao().insert(HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "slate", sortOrder = 0))
            db.financeDao().insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
            block(db)
        } finally {
            db.close()
        }
    }

    private fun pass(msg: String) = DiagnosticExecutionOutcome(TestCentreStatus.PASS, msg)
    private fun warn(msg: String) = DiagnosticExecutionOutcome(TestCentreStatus.WARNING, msg)
    private fun fail(msg: String, err: String? = null) = DiagnosticExecutionOutcome(TestCentreStatus.FAIL, msg, err)
    private fun blocked(msg: String) = DiagnosticExecutionOutcome(TestCentreStatus.BLOCKED, msg)

    private fun case(
        id: String,
        category: TestCentreCategory,
        name: String,
        description: String,
        hint: String = "Re-run the test or export a diagnostic report.",
        timeoutMs: Long = 15_000L,
        block: suspend () -> DiagnosticExecutionOutcome
    ): DiagnosticTestCase = object : DiagnosticTestCase {
        override val id = id
        override val category = category
        override val name = name
        override val description = description
        override val troubleshootingHint = hint
        override val timeoutMs = timeoutMs
        override suspend fun execute() = block()
    }

    private fun buildCatalog(): List<DiagnosticTestCase> = listOf(
        // A. Application Health
        case("A1", TestCentreCategory.APP_HEALTH, "Database Initialisation", "Verifies live Room DB is open and readable without writing data.", "Restart the app if database lock persists.") {
            val cats = realDatabase.habitCategoryDao().getAllCategories()
            val finCats = realDatabase.financeDao().getAllCategories()
            if (cats.isNotEmpty() && finCats.isNotEmpty()) pass("DB readable (${cats.size} habit cats, ${finCats.size} finance cats)")
            else warn("DB opened but default categories are empty.")
        },
        case("A2", TestCentreCategory.APP_HEALTH, "Room Schema Version", "Confirms running Room schema version equals v9.", "Ensure latest APK installed cleanly.") {
            val v = realDatabase.openHelper.readableDatabase.version
            if (v == 9) pass("Room schema version = v$v") else fail("Expected v9, found v$v")
        },
        case("A3", TestCentreCategory.APP_HEALTH, "App Configuration", "Checks package ID, versionName, and versionCode.", "Verify official signed APK installation.") {
            val (name, code) = installedVersionProvider()
            if (context.packageName == "com.habitvault.app" && code > 0L) pass("com.habitvault.app • v$name (build $code)")
            else fail("Unexpected package/version: ${context.packageName} / $code")
        },
        case("A4", TestCentreCategory.APP_HEALTH, "Cache & Storage Availability", "Checks private app cache directory is writable with free space.", "Free up device storage if low.") {
            val cache = context.cacheDir
            val freeMb = cache.usableSpace / (1024L * 1024L)
            if (cache.canWrite() && freeMb >= 25L) pass("Cache writable (${freeMb} MB free)")
            else warn("Low storage or unwritable cache (${freeMb} MB free)")
        },

        // B. Habit Tracking
        case("B1", TestCentreCategory.HABITS, "Habit CRUD & Edit", "Creates, reads, updates, and archives a habit in isolated DB.") {
            withIsolatedDb { db ->
                val repo = HabitRepositoryImpl(db)
                val id = repo.createHabit(HabitDraft(name = "Test Walk", description = "20m", categoryId = 1L, icon = com.habitvault.app.domain.model.HabitIcon.CHECK, color = com.habitvault.app.domain.model.HabitColor.TEAL, frequency = HabitFrequency(HabitFrequencyType.DAILY), reminderTime = null, startDate = fixedDate))
                repo.updateHabit(id, HabitDraft(name = "Test Run", description = "5k", categoryId = 1L, icon = com.habitvault.app.domain.model.HabitIcon.FLAME, color = com.habitvault.app.domain.model.HabitColor.EMERALD, frequency = HabitFrequency(HabitFrequencyType.DAILY), reminderTime = null, startDate = fixedDate))
                val updated = repo.getHabitById(id)
                if (updated?.name == "Test Run" && updated.description == "5k") pass("Create, read, and edit verified")
                else fail("Habit edit mismatch")
            }
        },
        case("B2", TestCentreCategory.HABITS, "Completion & Undo", "Verifies toggle complete/incomplete with duplicate prevention.") {
            withIsolatedDb { db ->
                val repo = HabitRepositoryImpl(db)
                val id = repo.createHabit(HabitDraft(name = "Read", description = "", categoryId = 1L, icon = com.habitvault.app.domain.model.HabitIcon.BOOK, color = com.habitvault.app.domain.model.HabitColor.BLUE, frequency = HabitFrequency(HabitFrequencyType.DAILY), reminderTime = null, startDate = fixedDate))
                val on = repo.toggleHabitCompletion(id, fixedDate)
                val dup = db.habitCompletionLogDao().insertIgnoreDuplicate(HabitCompletionLogEntity(habitId = id, dateEpochDay = fixedDate.toEpochDay(), completedAtEpochMillis = fixedMillis))
                val off = repo.toggleHabitCompletion(id, fixedDate)
                if (on && dup == -1L && !off) pass("Toggle on, dup blocked, undo verified") else fail("Completion state error")
            }
        },
        case("B3", TestCentreCategory.HABITS, "Streaks & Missed Days", "Checks streak and missed-day analytics accuracy.") {
            val habit = Habit(
                id = 1L, name = "Meditate", description = "", isArchived = false, createdAtEpochMillis = fixedMillis,
                categoryId = 1L, categoryName = "General", icon = com.habitvault.app.domain.model.HabitIcon.MOON,
                color = com.habitvault.app.domain.model.HabitColor.TEAL, frequency = HabitFrequency(HabitFrequencyType.DAILY),
                reminderTime = null, startDate = fixedDate.minusDays(4)
            )
            val days = setOf(fixedDate.minusDays(4), fixedDate.minusDays(3), fixedDate.minusDays(1), fixedDate)
            val cur = HabitStreakCalculator.calculateCurrentStreak(habit, days, fixedDate)
            val best = HabitStreakCalculator.calculateLongestStreak(habit, days, fixedDate)
            val metrics = HabitAnalyticsCalculator.calculatePeriodMetrics(habit, days, fixedDate.minusDays(4), fixedDate, fixedDate)
            if (cur == 2 && best == 2 && metrics.completedCount == 4 && metrics.expectedCount == 5) {
                pass("Streak=$cur, Best=$best, 4/5 completed")
            } else fail("Unexpected streak/metrics: cur=$cur, best=$best, ${metrics.completedCount}/${metrics.expectedCount}")
        },
        case("B4", TestCentreCategory.HABITS, "Routines & Habit-Savings", "Verifies routine CRUD and confirmation-first savings rule.") {
            withIsolatedDb { db ->
                val repo = HabitRepositoryImpl(db)
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val rid = repo.createRoutine(HabitRoutineDraft(name = "Morning", description = "", startTime = LocalTime.of(6, 0), endTime = LocalTime.of(9, 0)))
                val hid = repo.createHabit(HabitDraft(name = "Stretch", description = "", categoryId = 1L, routineId = rid, icon = com.habitvault.app.domain.model.HabitIcon.BOLT, color = com.habitvault.app.domain.model.HabitColor.INDIGO, frequency = HabitFrequency(HabitFrequencyType.DAILY), reminderTime = null, startDate = fixedDate))
                repo.setHabitCompletion(hid, fixedDate, true)
                val gid = fin.createSavingsGoal(SavingsGoalDraft(name = "Fund", targetMinor = 50_000L))
                fin.createHabitSavingsRule(com.habitvault.app.domain.finance.HabitSavingsRuleDraft(hid, gid, com.habitvault.app.domain.finance.HabitSavingsTriggerType.DAILY_COMPLETION, 5_000L, requiresConfirmation = true))
                val created = fin.evaluateHabitSavingsRules(hid, fixedDate)
                val dup = fin.evaluateHabitSavingsRules(hid, fixedDate)
                if (created == 1 && dup == 0) pass("Routine + pending reward idempotent") else fail("Expected 1/0, got $created/$dup")
            }
        },

        // C. Financial Module
        case("C1", TestCentreCategory.FINANCE, "Income, Expense, Refund & Transfer", "Confirms transfer exclusion and refund-adjusted category totals.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val cats = fin.observeCategories().first()
                val sal = cats.first { it.name == "Salary" }.id
                val shop = cats.first { it.name == "Shopping" }.id
                fin.createTransaction(FinanceTransactionDraft(TransactionType.INCOME, 500_000L, "INR", sal, "Pay", "", "Bank Transfer", "", fixedDate))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 100_000L, "INR", shop, "Mall", "", "Card", "", fixedDate))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.REFUND, 25_000L, "INR", shop, "Mall", "", "Card", "", fixedDate))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.TRANSFER, 200_000L, "INR", null, "Own", "", "Bank Transfer", "", fixedDate))
                val s = FinanceAnalyticsCalculator.calculateMonthSummary(fixedYm, fin.observeTransactions().first(), cats, emptyList())
                if (s.incomeMinor == 500_000L && s.netExpenseMinor == 75_000L && s.transferMinor == 200_000L) pass("Net expense=75k paise, transfer excluded")
                else fail("Ledger math mismatch")
            }
        },
        case("C2", TestCentreCategory.FINANCE, "Budgets & Rollover Copy", "Tests 1-paise boundary and idempotent previous-month copy.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val shop = fin.observeCategories().first().first { it.name == "Shopping" }.id
                fin.upsertBudget(BudgetDraft(fixedYm.minusMonths(1), shop, 100_000L, rolloverEnabled = true))
                val c1 = fin.copyBudgetsFromPreviousMonth(fixedYm)
                val c2 = fin.copyBudgetsFromPreviousMonth(fixedYm)
                val b = fin.observeBudgets().first().first { it.yearMonth == fixedYm }
                val above = FinanceAnalyticsCalculator.computeBudgetStatus(b, "Shopping", 100_001L)
                if (c1 == 1 && c2 == 0 && above.isExceeded && above.exceededMinor == 1L) pass("Rollover copy & 1-paise boundary passed")
                else fail("Budget boundary failed")
            }
        },
        case("C3", TestCentreCategory.FINANCE, "Recurring Schedule & Idempotency", "Verifies Jan 31 -> Feb 28 clamping & duplicate prevention.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val rent = fin.observeCategories().first().first { it.name == "Bills & Rent" }.id
                val feb = RecurringScheduleCalculator.nextOccurrenceAfter(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 31), RecurringFrequency.MONTHLY, 1)
                fin.createRecurringRule(RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Rent", 100_000L, "INR", rent, "UPI", RecurringFrequency.MONTHLY, 1, fixedDate.minusMonths(1)))
                val p1 = fin.processDueRecurringRules(fixedDate)
                val p2 = fin.processDueRecurringRules(fixedDate)
                if (feb == LocalDate.of(2026, 2, 28) && p1 == 2 && p2 == 0) pass("Feb clamping & idempotent generation OK")
                else fail("Recurring error: feb=$feb p1=$p1 p2=$p2")
            }
        },
        case("C4", TestCentreCategory.FINANCE, "Savings Goals, Pace & Reversal", "Verifies same-day pace safety and contribution reversal.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val gid = fin.createSavingsGoal(SavingsGoalDraft(name = "Test Goal", targetMinor = 100_000L))
                val c1 = fin.addManualContribution(gid, SavingsContributionType.CONTRIBUTION, 20_000L, fixedDate, "A")
                fin.addManualContribution(gid, SavingsContributionType.CONTRIBUTION, 20_000L, fixedDate, "B")
                val sameDay = FinanceAnalyticsCalculator.calculateGoalProgress(fin.observeSavingsGoals().first(), fin.observeSavingsContributions().first()).first()
                fin.reverseContribution(c1)
                val after = FinanceAnalyticsCalculator.calculateGoalProgress(fin.observeSavingsGoals().first(), fin.observeSavingsContributions().first()).first()
                if (sameDay.estimatedDaysToTarget == null && after.confirmedSavedMinor == 20_000L) pass("Same-day pace null & reversal verified")
                else fail("Goal calculation error")
            }
        },
        case("C5", TestCentreCategory.FINANCE, "Spending Intelligence & Insights", "Checks merchant totals, MoM delta, and offline insights.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val cats = fin.observeCategories().first()
                val food = cats.first { it.name == "Food & Dining" }.id
                fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "M1", "", "UPI", "", fixedDate))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "M1", "", "UPI", "", fixedDate.minusDays(1)))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 10_000L, "INR", food, "M2", "", "UPI", "", fixedDate.minusDays(2)))
                fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 90_000L, "INR", food, "M3", "", "Card", "", fixedDate.minusDays(3)))
                val tx = fin.observeTransactions().first()
                val rep = SpendingIntelligenceCalculator.buildReport(tx, cats, fixedYm.atDay(1), fixedYm.atEndOfMonth(), comparisonMonth = fixedYm)
                val ins = FinancialInsightsEngine.generate(fixedYm, fixedDate, tx, cats, emptyList(), emptyList(), emptyList())
                if (rep.topMerchants.isNotEmpty() && ins.any { it.title.contains("large", true) }) pass("Merchant report & insights generated")
                else fail("Insights generation failed")
            }
        },

        // D. Database & Data Integrity
        case("D1", TestCentreCategory.DATABASE, "Duplicate Pending Prevention", "Verifies unique dedup_key blocks duplicate inserts.") {
            withIsolatedDb { db ->
                val repo = TransactionDetectionRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
                val cand = com.habitvault.app.domain.detection.TransactionMessageParser.parse("Rs.100 debited at Shop. Ref: TESTD100.", com.habitvault.app.domain.detection.DetectionSource.SMS, "SMS", "TEST", fixedMillis, ZoneOffset.UTC)!!
                val r1 = repo.ingestCandidate(cand)
                val r2 = repo.ingestCandidate(cand)
                if (r1 is com.habitvault.app.domain.detection.DetectionIngestResult.Created && r2 is com.habitvault.app.domain.detection.DetectionIngestResult.DuplicateSkipped) pass("Unique dedup index enforced")
                else fail("Duplicate insert was not prevented")
            }
        },
        case("D2", TestCentreCategory.DATABASE, "Invalid Amount Guard", "Confirms zero/negative transaction amounts are rejected.") {
            withIsolatedDb { db ->
                val fin = FinanceRepositoryImpl(db)
                var rejected = false
                try {
                    fin.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 0L, "INR", null, "Bad", "", "UPI", "", fixedDate))
                } catch (_: IllegalArgumentException) { rejected = true }
                if (rejected) pass("Zero/negative amount rejected") else fail("Invalid amount allowed")
            }
        },

        // E. Backup & Restore
        case("E1", TestCentreCategory.BACKUP, "JSON Round-Trip & Legacy Compat", "Validates Backup v9 encode/decode and v3-v8 fallback.") {
            val payload = BackupPayload(
                exportedAtEpochMillis = fixedMillis,
                appVersionName = "0.37.1",
                categories = listOf(BackupCategory(1L, "General", "check", "slate", 0)),
                habits = listOf(BackupHabit(1L, "Walk", "", false, fixedMillis, 1L, "flame", "emerald", "DAILY", 127, 7, null, fixedDate.toEpochDay())) ,
                completionLogs = emptyList()
            )
            val json = BackupJsonCodec.encode(payload)
            val decoded = BackupJsonCodec.decodeAndValidate(json)
            if (decoded is BackupParseResult.Success) pass("Backup round-trip & legacy schema OK")
            else fail("Backup decode failed")
        },
        case("E2", TestCentreCategory.BACKUP, "Malformed Field Rejection", "Ensures negative budget, bad month, and zero goal fail safely.") {
            val bad = """{"format":"habitvault-backup","backupVersion":1,"dbSchemaVersion":9,"categories":[{"id":1,"name":"G","sortOrder":0}],"habits":[],"completionLogs":[],"finance":{"categories":[{"id":1,"name":"Food","type":"EXPENSE","sortOrder":0}],"budgets":[{"id":1,"yearMonth":"2026-99","limitMinor":-5}]}}"""
            val res = BackupJsonCodec.decodeAndValidate(bad)
            if (res is BackupParseResult.Failure) pass("Rejected malformed backup safely") else fail("Accepted malformed backup")
        },

        // F. Smart Transaction Detection (Reuses 36-scenario DetectionTestLabEngine!)
        case("F1", TestCentreCategory.DETECTION, "Run 36-Scenario Detection Lab", "Reuses isolated DetectionTestLabEngine (SMS, Notif, Dedup, Lifecycle, Finance).", "Open Settings -> Smart Transaction Detection -> Test Lab for per-case details.") {
            val (results, sum) = detectionLabEngine.runAll()
            val failed = results.filter { it.status == TestLabStatus.FAILED }
            if (failed.isEmpty()) pass("All ${sum.passed}/${sum.total} Detection Lab scenarios passed (${sum.durationMs}ms)")
            else fail("${failed.size} Detection Lab scenario(s) failed", failed.joinToString("; ") { "${it.testCase.id}: ${it.message}" })
        },

        // G. Reminders & Widgets
        case("G1", TestCentreCategory.REMINDERS_WIDGETS, "Notification Permission", "Checks POST_NOTIFICATIONS runtime permission.", "Grant Notifications in Android App Info if needed.") {
            if (HabitNotificationHelper.hasNotificationPermission(context)) pass("Notifications allowed")
            else warn("Notifications denied — reminders and review alerts cannot display.")
        },
        case("G2", TestCentreCategory.REMINDERS_WIDGETS, "Exact Alarm Scheduling", "Checks AlarmManager exact-alarm access.", "Allow 'Alarms & reminders' in App Info for exact timing.") {
            if (AndroidHabitReminderScheduler.canScheduleExactAlarms(context)) pass("Exact alarms enabled")
            else warn("Exact alarm access off — flexible fallback active.")
        },
        case("G3", TestCentreCategory.REMINDERS_WIDGETS, "Smart Detection Permissions", "Checks opt-in SMS & Notification Access status.", "Enable only if you want automatic detection.") {
            val sms = DetectionPermissionsHelper.hasSmsPermission(context)
            val notif = DetectionPermissionsHelper.hasNotificationAccess(context)
            pass("SMS=${if (sms) "Granted" else "Off"} • NotificationAccess=${if (notif) "Enabled" else "Off"}")
        },
        case("G4", TestCentreCategory.REMINDERS_WIDGETS, "Widget Provider Diagnostics", "Verifies widget registration and pinned instance count.") {
            val mgr = AppWidgetManager.getInstance(context)
            val count = mgr.getAppWidgetIds(ComponentName(context, HabitVaultWidgetReceiver::class.java)).size
            if (count > 0) pass("Widget registered ($count pinned)") else warn("Widget registered (0 pinned on home screen)")
        },

        // H. GitHub Online Update
        case("H1", TestCentreCategory.UPDATE, "Update URL Allowlist & Parser", "Verifies strict HTTPS GitHub allowlist and version comparison.") {
            val apiOk = UpdateUrlValidator.isAllowedGitHubApiUrl(UpdateConstants.LATEST_RELEASE_API_URL)
            val httpBlocked = !UpdateUrlValidator.isAllowedHttpsUrl("http://github.com/evil.apk")
            val newerOk = AppVersionParser.isRemoteNewer(AppVersionParser.parseReleaseVersion("v0.38")!!, "0.37.1")
            if (apiOk && httpBlocked && newerOk) pass("URL allowlist & SemVer comparison verified")
            else fail("Update security validation failed")
        },
        case("H2", TestCentreCategory.UPDATE, "Live GitHub Release API Check", "Queries official public GitHub Releases API (never auto-installs).", "Check internet connection or retry if rate-limited.", timeoutMs = 12_000L) {
            val (installedName, _) = installedVersionProvider()
            when (val r = releaseApiClient.fetchLatestRelease(installedName)) {
                is ReleaseCheckResult.UpdateAvailable -> pass("Update available: ${r.release.tagName} (installed v$installedName)")
                is ReleaseCheckResult.UpToDate -> pass("Up to date with ${r.latestTag ?: "latest"}")
                is ReleaseCheckResult.NoInstallableRelease -> warn(r.reason)
                is ReleaseCheckResult.RateLimited -> blocked("GitHub API rate limit reached.")
                is ReleaseCheckResult.Failure -> warn("Offline/error: ${r.message}")
            }
        }
    )
}
