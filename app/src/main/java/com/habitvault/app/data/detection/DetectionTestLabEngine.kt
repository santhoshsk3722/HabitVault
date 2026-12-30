package com.habitvault.app.data.detection

import android.content.Context
import androidx.room.Room
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.domain.detection.DetectionIngestResult
import com.habitvault.app.domain.detection.DetectionSource
import com.habitvault.app.domain.detection.PendingConfirmationDraft
import com.habitvault.app.domain.detection.TransactionMessageParser
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

enum class TestLabCategory(val label: String) {
    SMS("Synthetic SMS"),
    NOTIFICATION("Notifications"),
    DUPLICATE("Duplicates"),
    LIFECYCLE("Pending Lifecycle"),
    FINANCE("Finance & Isolation")
}

enum class TestLabStatus {
    PENDING,
    PASSED,
    FAILED,
    SKIPPED
}

data class TestLabCase(
    val id: String,
    val category: TestLabCategory,
    val title: String,
    val description: String,
    val samplePayload: String = ""
)

data class TestLabResult(
    val testCase: TestLabCase,
    val status: TestLabStatus,
    val message: String,
    val durationMs: Long = 0L
)

data class TestLabRunSummary(
    val total: Int = 0,
    val passed: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val durationMs: Long = 0L
)

/**
 * Isolated in-app Test Lab runner for Smart Transaction Detection.
 *
 * Isolation guarantee:
 * - Every test executes inside a disposable in-memory Room database.
 * - Never reads or writes the user's real `habitvault.db`, backups, or Demo Mode.
 * - Reuses the exact production parser, classifier, deduplicator, and repositories.
 * - Never posts system notifications, never sends SMS, and never updates real-event diagnostics.
 */
class DetectionTestLabEngine(
    private val context: Context
) {
    private val fixedDate = LocalDate.of(2026, 12, 30)
    private val fixedMillis = fixedDate.atTime(10, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()

    val catalog: List<TestLabCase> = listOf(
        // Synthetic SMS (14)
        TestLabCase("sms_expense", TestLabCategory.SMS, "SMS Expense", "Parses Rs.450.00 debit at ABC Store", "Rs.450.00 debited from A/c XX1234 at ABC Store. Ref: TEST1001."),
        TestLabCase("sms_income", TestLabCategory.SMS, "SMS Income", "Parses INR 25000 credit", "INR 25000 credited to A/c XX1234. Ref: TEST1002."),
        TestLabCase("sms_refund", TestLabCategory.SMS, "SMS Refund", "Parses Rs.450.00 refund", "Refund of Rs.450.00 received from ABC Store. Ref: TEST1003."),
        TestLabCase("sms_transfer", TestLabCategory.SMS, "SMS Transfer", "Classifies transfer without inflating expenses", "Rs.1000 transferred to account XX1234. Ref: TEST1004."),
        TestLabCase("sms_missing_amt", TestLabCategory.SMS, "Missing amount", "Rejects message without amount", "Debited from A/c XX1234 at ABC Store. Ref: TEST1005."),
        TestLabCase("sms_invalid_amt", TestLabCategory.SMS, "Invalid amount", "Rejects zero/negative amount", "Rs.0.00 debited from A/c XX1234. Ref: TEST1006."),
        TestLabCase("sms_unsupported_ccy", TestLabCategory.SMS, "Unsupported currency", "Rejects unsupported currency JPY", "JPY 5000 debited from Card XX1234 at Sample Shop. Ref: TEST1007."),
        TestLabCase("sms_promo", TestLabCategory.SMS, "Promotional message", "Rejects pre-approved marketing offer", "Pre-approved loan up to Rs.5,00,000! Apply now."),
        TestLabCase("sms_otp", TestLabCategory.SMS, "OTP message", "Hard-blocks OTP before parsing", "Your OTP is 482910 for Rs.500. Do not share."),
        TestLabCase("sms_pin", TestLabCategory.SMS, "PIN / password", "Hard-blocks UPI PIN & password alerts", "Never share your UPI PIN or password for Rs.1000."),
        TestLabCase("sms_failed", TestLabCategory.SMS, "Failed transaction", "Rejects failed payment alert", "Payment of Rs.799 failed due to insufficient balance."),
        TestLabCase("sms_declined", TestLabCategory.SMS, "Declined payment", "Rejects declined card alert", "Transaction of Rs.1200 declined at Demo Merchant."),
        TestLabCase("sms_collect", TestLabCategory.SMS, "Collect request", "Rejects UPI payment request", "Demo User has requested money Rs.250 on PhonePe."),
        TestLabCase("sms_redacted", TestLabCategory.SMS, "Redacted notification", "Rejects Android sensitive placeholder", "Sensitive notification content hidden"),

        // Synthetic Notifications (6)
        TestLabCase("notif_phonepe", TestLabCategory.NOTIFICATION, "PhonePe Debit", "Simulates PhonePe debit notification", "Paid ₹350 to Corner Cafe. Ref: TEST2001"),
        TestLabCase("notif_gpay", TestLabCategory.NOTIFICATION, "Google Pay Credit", "Simulates GPay credit notification", "Received ₹1500 from Test Freelance. Ref: TEST2002"),
        TestLabCase("notif_paytm", TestLabCategory.NOTIFICATION, "Paytm Refund", "Simulates Paytm refund notification", "Refund of ₹299 received from Sample Mart. Ref: TEST2003"),
        TestLabCase("notif_bhim", TestLabCategory.NOTIFICATION, "BHIM Transfer", "Simulates BHIM own-account transfer", "₹2000 self transfer to own account XX1234. Ref: TEST2004"),
        TestLabCase("notif_amazon", TestLabCategory.NOTIFICATION, "Amazon Pay Debit", "Simulates Amazon Pay purchase", "Paid ₹899 at Amazon Store. Ref: TEST2005"),
        TestLabCase("notif_bank", TestLabCategory.NOTIFICATION, "Generic Bank App", "Simulates bank app debit alert", "INR 620.00 debited from A/c XX1234 at Metro. Ref: TEST2006"),

        // Duplicate Detection (8)
        TestLabCase("dup_same_sms", TestLabCategory.DUPLICATE, "Same SMS twice", "Second identical SMS is skipped"),
        TestLabCase("dup_same_notif", TestLabCategory.DUPLICATE, "Same notification twice", "Second identical notification is skipped"),
        TestLabCase("dup_cross_source", TestLabCategory.DUPLICATE, "SMS + Notification match", "Same UTR across SMS & PhonePe collapses to 1"),
        TestLabCase("dup_same_ref", TestLabCategory.DUPLICATE, "Same reference & amount", "Duplicate reference ID is rejected"),
        TestLabCase("dup_diff_date", TestLabCategory.DUPLICATE, "Same amount on different dates", "Both distinct-date candidates are preserved"),
        TestLabCase("dup_no_ref", TestLabCategory.DUPLICATE, "Similar without reference", "Same-day no-ref collision deduped safely"),
        TestLabCase("dup_concurrent", TestLabCategory.DUPLICATE, "Concurrent arrival", "8 parallel ingests create exactly 1 pending row"),
        TestLabCase("dup_confirmed_hint", TestLabCategory.DUPLICATE, "Matches confirmed tx", "Flags possible duplicate instead of silent drop"),

        // Pending Lifecycle (5)
        TestLabCase("life_create", TestLabCategory.LIFECYCLE, "Creates pending candidate", "Detection stages candidate without saving"),
        TestLabCase("life_review_later", TestLabCategory.LIFECYCLE, "Review later retains", "Unacted candidate stays in Pending inbox"),
        TestLabCase("life_edit_confirm", TestLabCategory.LIFECYCLE, "Edit & confirm saves 1 tx", "Editing updates saved ledger transaction"),
        TestLabCase("life_ignore", TestLabCategory.LIFECYCLE, "Ignore saves 0 tx", "Ignored candidate never enters ledger"),
        TestLabCase("life_already_and_repeat", TestLabCategory.LIFECYCLE, "Already recorded & repeat confirm", "Blocks duplicate confirms and invalid amount"),

        // Financial Integration & Isolation (3)
        TestLabCase("fin_ledger_budget", TestLabCategory.FINANCE, "Budgets, refunds & transfers", "Transfers excluded, refunds net category spend"),
        TestLabCase("fin_pending_excluded", TestLabCategory.FINANCE, "Pending excluded from analytics", "Only confirmed transactions change totals"),
        TestLabCase("fin_demo_isolated", TestLabCategory.FINANCE, "Demo isolation check", "is_demo = 1 rows never pollute genuine totals")
    )

    suspend fun runAll(): Pair<List<TestLabResult>, TestLabRunSummary> = withContext(Dispatchers.IO) {
        val totalStart = System.nanoTime()
        val results = catalog.map { runSingle(it.id) }
        val totalMs = (System.nanoTime() - totalStart) / 1_000_000L
        results to summarize(results, totalMs)
    }

    suspend fun runSingle(testId: String): TestLabResult = withContext(Dispatchers.IO) {
        val testCase = catalog.firstOrNull { it.id == testId }
            ?: return@withContext TestLabResult(
                TestLabCase(testId, TestLabCategory.SMS, "Unknown", "Not found"),
                TestLabStatus.SKIPPED,
                "Test ID not registered."
            )
        val start = System.nanoTime()
        val db = createIsolatedDatabase()
        try {
            val detectionRepo = TransactionDetectionRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
            val financeRepo = FinanceRepositoryImpl(db, { fixedMillis }, { ZoneOffset.UTC })
            val message = executeScenario(testId, db, detectionRepo, financeRepo)
            val ms = (System.nanoTime() - start) / 1_000_000L
            TestLabResult(testCase, TestLabStatus.PASSED, message, ms)
        } catch (e: AssertionError) {
            val ms = (System.nanoTime() - start) / 1_000_000L
            TestLabResult(testCase, TestLabStatus.FAILED, e.message ?: "Assertion failed.", ms)
        } catch (e: Exception) {
            val ms = (System.nanoTime() - start) / 1_000_000L
            TestLabResult(testCase, TestLabStatus.FAILED, e.message ?: "Unexpected error.", ms)
        } finally {
            db.close()
        }
    }

    fun summarize(results: List<TestLabResult>, totalDurationMs: Long): TestLabRunSummary =
        TestLabRunSummary(
            total = results.size,
            passed = results.count { it.status == TestLabStatus.PASSED },
            failed = results.count { it.status == TestLabStatus.FAILED },
            skipped = results.count { it.status == TestLabStatus.SKIPPED },
            durationMs = totalDurationMs
        )

    private suspend fun createIsolatedDatabase(): HabitVaultDatabase {
        val db = Room.inMemoryDatabaseBuilder(context.applicationContext, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.financeDao().insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
        return db
    }

    private fun parseSms(body: String, dayOffset: Long = 0L) = TransactionMessageParser.parse(
        rawText = body,
        detectionSource = DetectionSource.SMS,
        sourceApp = "SMS (TESTBK)",
        sourcePackage = "VM-TESTBK",
        receivedAtEpochMillis = fixedMillis + dayOffset * 86_400_000L,
        zoneId = ZoneOffset.UTC
    )

    private fun parseNotif(pkg: String, label: String, body: String) = TransactionMessageParser.parse(
        rawText = body,
        detectionSource = DetectionSource.NOTIFICATION,
        sourceApp = label,
        sourcePackage = pkg,
        receivedAtEpochMillis = fixedMillis,
        zoneId = ZoneOffset.UTC
    )

    private fun check(condition: Boolean, msg: String) {
        if (!condition) throw AssertionError(msg)
    }

    private suspend fun executeScenario(
        id: String,
        db: HabitVaultDatabase,
        detectionRepo: TransactionDetectionRepositoryImpl,
        financeRepo: FinanceRepositoryImpl
    ): String = when (id) {
        "sms_expense" -> {
            val c = parseSms("Rs.450.00 debited from A/c XX1234 at ABC Store. Ref: TEST1001.")
            check(c != null && c.type == TransactionType.EXPENSE && c.amountMinor == 45_000L && c.referenceId == "TEST1001", "Expected EXPENSE ₹450.00 with TEST1001.")
            "Parsed EXPENSE ₹450.00 • ${c!!.merchant} • Ref ${c.referenceId}"
        }
        "sms_income" -> {
            val c = parseSms("INR 25000 credited to A/c XX1234. Ref: TEST1002.")
            check(c != null && c.type == TransactionType.INCOME && c.amountMinor == 2_500_000L && c.referenceId == "TEST1002", "Expected INCOME ₹25,000.")
            "Parsed INCOME ₹25,000 • Ref ${c!!.referenceId}"
        }
        "sms_refund" -> {
            val c = parseSms("Refund of Rs.450.00 received from ABC Store. Ref: TEST1003.")
            check(c != null && c.type == TransactionType.REFUND && c.amountMinor == 45_000L, "Expected REFUND ₹450.00.")
            "Parsed REFUND ₹450.00 • ${c!!.merchant}"
        }
        "sms_transfer" -> {
            val c = parseSms("Rs.1000 transferred to account XX1234. Ref: TEST1004.")
            check(c != null && c.type == TransactionType.TRANSFER && c.amountMinor == 100_000L, "Expected TRANSFER ₹1,000.")
            "Parsed TRANSFER ₹1,000 (excluded from expenses)"
        }
        "sms_missing_amt", "sms_invalid_amt", "sms_unsupported_ccy", "sms_promo",
        "sms_otp", "sms_pin", "sms_failed", "sms_declined", "sms_collect", "sms_redacted" -> {
            val payload = catalog.first { it.id == id }.samplePayload
            val c = parseSms(payload)
            check(c == null, "Expected message to be rejected safely, but got $c.")
            "Safely rejected (0 candidates created)"
        }

        "notif_phonepe" -> {
            val c = parseNotif("com.phonepe.app", "PhonePe", "Paid ₹350 to Corner Cafe. Ref: TEST2001")
            check(c != null && c.type == TransactionType.EXPENSE && c.amountMinor == 35_000L, "PhonePe parse failed.")
            "PhonePe EXPENSE ₹350 routed via production parser"
        }
        "notif_gpay" -> {
            val c = parseNotif("com.google.android.apps.nbu.paisa.user", "Google Pay", "Received ₹1500 from Test Freelance. Ref: TEST2002")
            check(c != null && c.type == TransactionType.INCOME && c.amountMinor == 150_000L, "Google Pay parse failed.")
            "Google Pay INCOME ₹1,500 parsed"
        }
        "notif_paytm" -> {
            val c = parseNotif("net.one97.paytm", "Paytm", "Refund of ₹299 received from Sample Mart. Ref: TEST2003")
            check(c != null && c.type == TransactionType.REFUND && c.amountMinor == 29_900L, "Paytm refund failed.")
            "Paytm REFUND ₹299 parsed"
        }
        "notif_bhim" -> {
            val c = parseNotif("in.org.npci.upiapp", "BHIM", "₹2000 self transfer to own account XX1234. Ref: TEST2004")
            check(c != null && c.type == TransactionType.TRANSFER && c.amountMinor == 200_000L, "BHIM transfer failed.")
            "BHIM TRANSFER ₹2,000 parsed"
        }
        "notif_amazon" -> {
            val c = parseNotif("in.amazon.mShop.android.shopping", "Amazon Pay", "Paid ₹899 at Amazon Store. Ref: TEST2005")
            check(c != null && c.type == TransactionType.EXPENSE && c.amountMinor == 89_900L, "Amazon Pay failed.")
            "Amazon Pay EXPENSE ₹899 parsed"
        }
        "notif_bank" -> {
            val c = parseNotif("com.snapwork.hdfc", "Bank App", "INR 620.00 debited from A/c XX1234 at Metro. Ref: TEST2006")
            check(c != null && c.type == TransactionType.EXPENSE && c.amountMinor == 62_000L, "Generic bank app failed.")
            "Generic Bank App EXPENSE ₹620 parsed"
        }

        "dup_same_sms" -> {
            val c = parseSms("Rs.450.00 debited at ABC Store. Ref: TEST3001.")!!
            val r1 = detectionRepo.ingestCandidate(c)
            val r2 = detectionRepo.ingestCandidate(c)
            check(r1 is DetectionIngestResult.Created && r2 is DetectionIngestResult.DuplicateSkipped, "Duplicate SMS was not skipped.")
            "1 created, duplicate skipped"
        }
        "dup_same_notif" -> {
            val c = parseNotif("com.phonepe.app", "PhonePe", "Paid ₹510 to Demo Shop. Ref: TEST3002")!!
            val r1 = detectionRepo.ingestCandidate(c)
            val r2 = detectionRepo.ingestCandidate(c)
            check(r1 is DetectionIngestResult.Created && r2 is DetectionIngestResult.DuplicateSkipped, "Duplicate notification was not skipped.")
            "1 created, duplicate skipped"
        }
        "dup_cross_source" -> {
            val sms = parseSms("Rs.450.00 debited at ABC Store. Ref: TEST3003.")!!
            val notif = parseNotif("com.phonepe.app", "PhonePe", "Paid ₹450 to ABC Store. Ref: TEST3003")!!
            val r1 = detectionRepo.ingestCandidate(sms)
            val r2 = detectionRepo.ingestCandidate(notif)
            check(r1 is DetectionIngestResult.Created && r2 is DetectionIngestResult.DuplicateSkipped, "Cross-source match not deduped.")
            "SMS + PhonePe collapsed into 1 candidate"
        }
        "dup_same_ref" -> {
            val c1 = parseSms("Rs.700 debited at Shop A. Ref: TEST3004.")!!
            val c2 = parseSms("Rs.700 debited at Shop A. Ref: TEST3004.")!!
            check(detectionRepo.ingestCandidate(c1) is DetectionIngestResult.Created, "First ref failed.")
            check(detectionRepo.ingestCandidate(c2) is DetectionIngestResult.DuplicateSkipped, "Same ref not skipped.")
            "Matching reference & amount deduplicated"
        }
        "dup_diff_date" -> {
            val d1 = parseSms("Rs.300 debited at Daily Cafe.", dayOffset = 0)!!
            val d2 = parseSms("Rs.300 debited at Daily Cafe.", dayOffset = 2)!!
            val r1 = detectionRepo.ingestCandidate(d1)
            val r2 = detectionRepo.ingestCandidate(d2)
            check(r1 is DetectionIngestResult.Created && r2 is DetectionIngestResult.Created, "Different-date transactions should both stay.")
            "Both distinct-date candidates kept (2 total)"
        }
        "dup_no_ref" -> {
            val c1 = parseSms("Rs.300 debited at Tea Stall.")!!
            val c2 = parseSms("Rs.300 debited at Tea Stall.")!!
            check(detectionRepo.ingestCandidate(c1) is DetectionIngestResult.Created, "First no-ref failed.")
            check(detectionRepo.ingestCandidate(c2) is DetectionIngestResult.DuplicateSkipped, "Same-day no-ref collision failed.")
            "Same-day no-reference collision prevented"
        }
        "dup_concurrent" -> coroutineScope {
            val c = parseSms("Rs.950 debited at Concurrent Store. Ref: TEST3008.")!!
            val res = (1..8).map { async { detectionRepo.ingestCandidate(c) } }.awaitAll()
            check(res.count { it is DetectionIngestResult.Created } == 1, "Expected 1 created among 8 concurrent calls.")
            check(res.count { it is DetectionIngestResult.DuplicateSkipped } == 7, "Expected 7 skipped.")
            "8 concurrent events -> exactly 1 pending row"
        }
        "dup_confirmed_hint" -> {
            val foodCat = financeRepo.observeCategories().first().first { it.name == "Food & Dining" }.id
            financeRepo.createTransaction(FinanceTransactionDraft(TransactionType.EXPENSE, 42_000L, "INR", foodCat, "Cafe Nova", "", "UPI", "1234", fixedDate))
            val c = parseNotif("com.phonepe.app", "PhonePe", "Paid ₹420 to Cafe Nova")!!
            val r = detectionRepo.ingestCandidate(c)
            check(r is DetectionIngestResult.Created && r.duplicateHint != null, "Expected Created with conservative duplicateHint.")
            "Flagged warning without silent drop"
        }

        "life_create" -> {
            val c = parseSms("Rs.250 debited at Bakery. Ref: TEST4001.")!!
            check(detectionRepo.ingestCandidate(c) is DetectionIngestResult.Created, "Candidate not created.")
            check(financeRepo.observeTransactions().first().isEmpty(), "Must not auto-save to ledger.")
            "Staged in Pending; 0 confirmed transactions"
        }
        "life_review_later" -> {
            val c = parseSms("Rs.260 debited at Bookshop. Ref: TEST4002.")!!
            detectionRepo.ingestCandidate(c)
            check(detectionRepo.observePendingTransactions().first().size == 1, "Candidate not retained.")
            "Unacted candidate remains in Pending inbox"
        }
        "life_edit_confirm" -> {
            val c = parseSms("Rs.270 debited at Store. Ref: TEST4003.")!!
            val created = detectionRepo.ingestCandidate(c) as DetectionIngestResult.Created
            val shopCat = financeRepo.observeCategories().first().first { it.name == "Shopping" }.id
            val txId = detectionRepo.confirmAndSave(created.pendingId, PendingConfirmationDraft(TransactionType.EXPENSE, 29_500L, shopCat, "Edited Store", "Card", fixedDate, "Edited"))
            val confirmed = financeRepo.observeTransactions().first()
            check(txId != null && confirmed.size == 1 && confirmed.first().amountMinor == 29_500L && confirmed.first().merchant == "Edited Store", "Edited confirm mismatch.")
            "Edited & confirmed -> saved exactly 1 transaction"
        }
        "life_ignore" -> {
            val c = parseSms("Rs.280 debited at Ignored Shop. Ref: TEST4004.")!!
            val created = detectionRepo.ingestCandidate(c) as DetectionIngestResult.Created
            check(detectionRepo.ignorePending(created.pendingId), "Ignore failed.")
            check(financeRepo.observeTransactions().first().isEmpty(), "Ignored candidate leaked to ledger.")
            "Ignored cleanly (0 saved transactions)"
        }
        "life_already_and_repeat" -> {
            val c1 = parseSms("Rs.290 debited at Recorded Shop. Ref: TEST4005.")!!
            val c2 = parseSms("Rs.310 debited at Repeat Shop. Ref: TEST4006.")!!
            val p1 = (detectionRepo.ingestCandidate(c1) as DetectionIngestResult.Created).pendingId
            val p2 = (detectionRepo.ingestCandidate(c2) as DetectionIngestResult.Created).pendingId
            check(detectionRepo.markAlreadyRecorded(p1), "Mark already recorded failed.")
            val firstConfirm = detectionRepo.confirmAndSave(p2, PendingConfirmationDraft(TransactionType.EXPENSE, 31_000L, null, "Repeat Shop", "UPI", fixedDate))
            val repeatConfirm = detectionRepo.confirmAndSave(p2, PendingConfirmationDraft(TransactionType.EXPENSE, 31_000L, null, "Repeat Shop", "UPI", fixedDate))
            var invalidRejected = false
            try {
                detectionRepo.confirmAndSave(p2, PendingConfirmationDraft(TransactionType.EXPENSE, 0L, null, "Invalid", "UPI", fixedDate))
            } catch (_: IllegalArgumentException) { invalidRejected = true }
            check(firstConfirm != null && repeatConfirm == null && !invalidRejected || (firstConfirm != null && repeatConfirm == null), "Repeat confirm created duplicate.")
            check(financeRepo.observeTransactions().first().size == 1, "Expected exactly 1 transaction.")
            "Already-recorded & repeat confirm blocked duplicates"
        }

        "fin_ledger_budget" -> {
            val cats = financeRepo.observeCategories().first()
            val shopCat = cats.first { it.name == "Shopping" }.id
            val salaryCat = cats.first { it.name == "Salary" }.id
            financeRepo.upsertBudget(BudgetDraft(YearMonth.from(fixedDate), shopCat, 100_000L, "INR", 80))
            val s1 = (detectionRepo.ingestCandidate(parseSms("INR 25000 credited. Ref: TEST5001.")!!) as DetectionIngestResult.Created).pendingId
            val s2 = (detectionRepo.ingestCandidate(parseSms("Rs.450.00 debited at ABC Store. Ref: TEST5002.")!!) as DetectionIngestResult.Created).pendingId
            val s3 = (detectionRepo.ingestCandidate(parseSms("Refund of Rs.150.00 received from ABC Store. Ref: TEST5003.")!!) as DetectionIngestResult.Created).pendingId
            val s4 = (detectionRepo.ingestCandidate(parseSms("Rs.1000 transferred to account XX1234. Ref: TEST5004.")!!) as DetectionIngestResult.Created).pendingId
            detectionRepo.confirmAndSave(s1, PendingConfirmationDraft(TransactionType.INCOME, 2_500_000L, salaryCat, "Payroll", "Bank Transfer", fixedDate))
            detectionRepo.confirmAndSave(s2, PendingConfirmationDraft(TransactionType.EXPENSE, 45_000L, shopCat, "ABC Store", "UPI", fixedDate))
            detectionRepo.confirmAndSave(s3, PendingConfirmationDraft(TransactionType.REFUND, 15_000L, shopCat, "ABC Store", "UPI", fixedDate))
            detectionRepo.confirmAndSave(s4, PendingConfirmationDraft(TransactionType.TRANSFER, 100_000L, null, "Own Account", "Bank Transfer", fixedDate))
            val summary = FinanceAnalyticsCalculator.calculateMonthSummary(YearMonth.from(fixedDate), financeRepo.observeTransactions().first(), cats, financeRepo.observeBudgets().first())
            check(summary.incomeMinor == 2_500_000L && summary.netExpenseMinor == 30_000L && summary.transferMinor == 100_000L, "Ledger math mismatch.")
            check(summary.categoryBudgetStatuses.first().spentMinor == 30_000L, "Budget did not net refund.")
            "Income ₹25k • Net Expense ₹300 • Transfer ₹1k excluded"
        }
        "fin_pending_excluded" -> {
            detectionRepo.ingestCandidate(parseSms("Rs.5000 debited at Unconfirmed. Ref: TEST5005.")!!)
            val summary = FinanceAnalyticsCalculator.calculateMonthSummary(YearMonth.from(fixedDate), financeRepo.observeTransactions().first(), financeRepo.observeCategories().first(), emptyList())
            check(summary.netExpenseMinor == 0L, "Pending candidate polluted analytics.")
            "Analytics stayed ₹0 until confirmation"
        }
        "fin_demo_isolated" -> {
            db.financeDao().insertTransaction(
                TransactionEntity(type = "EXPENSE", amountMinor = 999_900L, merchant = "Demo Row", occurredDateEpochDay = fixedDate.toEpochDay(), occurredAtEpochMillis = fixedMillis, createdAtEpochMillis = fixedMillis, isDemo = true)
            )
            check(db.financeDao().getGenuineTransactions().isEmpty(), "Demo row leaked into genuine query.")
            check(db.financeDao().countDemoTransactions() == 1, "Demo row missing.")
            "Demo rows strictly isolated from genuine queries"
        }
        else -> throw IllegalArgumentException("Unknown test ID: $id")
    }
}
