package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.demo.DemoDataManager
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.detection.DetectionPreferencesStore
import com.habitvault.app.data.detection.PendingTransactionManager
import com.habitvault.app.data.detection.TransactionDetectionRepositoryImpl
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.repository.HabitRepositoryImpl
import com.habitvault.app.domain.detection.DetectionConfidence
import com.habitvault.app.domain.detection.DetectionIngestResult
import com.habitvault.app.domain.detection.DetectionSource
import com.habitvault.app.domain.detection.PendingConfirmationDraft
import com.habitvault.app.domain.detection.TransactionMessageParser
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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

/**
 * Unit tests using strictly synthetic, non-personal message fixtures.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TransactionDetectionTest {

    private lateinit var context: Context
    private lateinit var db: HabitVaultDatabase
    private lateinit var detectionRepo: TransactionDetectionRepositoryImpl
    private lateinit var financeRepo: FinanceRepositoryImpl
    private lateinit var habitRepo: HabitRepositoryImpl
    private lateinit var prefsStore: DetectionPreferencesStore
    private lateinit var manager: PendingTransactionManager
    private val fixedDate = LocalDate.of(2026, 12, 30)
    private val fixedMillis = fixedDate.atTime(10, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val dateProvider = object : CurrentDateProvider {
        override val currentDate: StateFlow<LocalDate> = MutableStateFlow(fixedDate)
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
        db.habitCategoryDao().insert(
            HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "slate", sortOrder = 0)
        )
        detectionRepo = TransactionDetectionRepositoryImpl(db, nowEpochMillis = { fixedMillis }, zoneIdProvider = { ZoneOffset.UTC })
        financeRepo = FinanceRepositoryImpl(db, nowEpochMillis = { fixedMillis }, zoneIdProvider = { ZoneOffset.UTC })
        habitRepo = HabitRepositoryImpl(db, nowEpochMillis = { fixedMillis })
        prefsStore = DetectionPreferencesStore(context)
        prefsStore.save(DetectionPreferences())
        manager = PendingTransactionManager(context, prefsStore, detectionRepo, zoneIdProvider = { ZoneOffset.UTC })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun parsesSyntheticExpenseIncomeRefundAndTransferFormats() {
        val expense = TransactionMessageParser.parse(
            rawText = "Rs. 450.50 debited from A/c XX4821 on 29-12-2026 paid to ABC Store via UPI Ref 612345678901.",
            detectionSource = DetectionSource.SMS,
            sourceApp = "SMS (SYNTHBK)",
            sourcePackage = "VM-SYNTHBK",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(expense)
        assertEquals(TransactionType.EXPENSE, expense!!.type)
        assertEquals(45_050L, expense.amountMinor)
        assertEquals("INR", expense.currencyCode)
        assertEquals("ABC Store", expense.merchant)
        assertEquals("4821", expense.accountLast4)
        assertEquals("612345678901", expense.referenceId)
        assertEquals(LocalDate.of(2026, 12, 29), expense.occurredDate)
        assertEquals(DetectionConfidence.HIGH, expense.confidence)
        assertEquals("Shopping", expense.suggestedCategoryHint)

        val income = TransactionMessageParser.parse(
            rawText = "INR 65,000.00 credited to Acct XX9910 on 28 Dec 2026 from Example Payroll. Salary credited.",
            detectionSource = DetectionSource.SMS,
            sourceApp = "SMS (SYNTHBK)",
            sourcePackage = "VM-SYNTHBK",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(income)
        assertEquals(TransactionType.INCOME, income!!.type)
        assertEquals(6_500_000L, income.amountMinor)
        assertEquals(LocalDate.of(2026, 12, 28), income.occurredDate)
        assertEquals("Salary", income.suggestedCategoryHint)

        val refund = TransactionMessageParser.parse(
            rawText = "Refund of ₹320 processed to card XX1234 on 30/12/26 at Sample Mart.",
            detectionSource = DetectionSource.NOTIFICATION,
            sourceApp = "PhonePe",
            sourcePackage = "com.phonepe.app",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(refund)
        assertEquals(TransactionType.REFUND, refund!!.type)
        assertEquals(32_000L, refund.amountMinor)
        assertEquals(LocalDate.of(2026, 12, 30), refund.occurredDate)

        val transfer = TransactionMessageParser.parse(
            rawText = "₹10,000 debited from A/c XX4821 for self transfer to own account. Ref 998877665544.",
            detectionSource = DetectionSource.SMS,
            sourceApp = "SMS (SYNTHBK)",
            sourcePackage = "VM-SYNTHBK",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )
        assertNotNull(transfer)
        assertEquals(TransactionType.TRANSFER, transfer!!.type)
        assertNull(transfer.suggestedCategoryHint)
    }

    @Test
    fun blocksOtpsSensitiveCredentialsPromotionsAndRedactedPlaceholders() {
        val blockedSamples = listOf(
            "Your OTP is 482910 for Rs 500 transaction. Do not share.",
            "Enter UPI PIN to approve Rs 1000 payment.",
            "Use verification code 123456 for login.",
            "Sensitive notification content hidden",
            "Pre-approved loan up to Rs. 5,00,000! Apply now.",
            "Payment of ₹799 failed due to insufficient balance.",
            "Sample User has requested money ₹250 on PhonePe.",
            "Credit card bill generated for INR 4,200. Minimum due Rs 200.",
            "Paid at Coffee Shop without any amount mentioned",
            "Debited Rs. 0.00 test alert",
            "Debited Rs. -50 invalid alert"
        )
        blockedSamples.forEach { sample ->
            val parsed = TransactionMessageParser.parse(
                rawText = sample,
                detectionSource = DetectionSource.SMS,
                sourceApp = "SMS",
                sourcePackage = "TEST",
                receivedAtEpochMillis = fixedMillis,
                zoneId = ZoneOffset.UTC
            )
            assertNull("Expected blocked/null for: $sample", parsed)
        }
    }

    @Test
    fun deduplicatesSmsAndNotificationAndHandlesConcurrentEventsSafely() = runTest {
        val sms = TransactionMessageParser.parse(
            rawText = "Rs. 450 debited paid to ABC Store via UPI Ref 776655443322.",
            detectionSource = DetectionSource.SMS,
            sourceApp = "SMS (SYNTHBK)",
            sourcePackage = "VM-SYNTHBK",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )!!
        val notif = TransactionMessageParser.parse(
            rawText = "Paid ₹450 to ABC Store UPI Ref: 776655443322",
            detectionSource = DetectionSource.NOTIFICATION,
            sourceApp = "PhonePe",
            sourcePackage = "com.phonepe.app",
            receivedAtEpochMillis = fixedMillis + 1_000L,
            zoneId = ZoneOffset.UTC
        )!!

        val results = (1..8).map { i ->
            async { detectionRepo.ingestCandidate(if (i % 2 == 0) sms else notif) }
        }.awaitAll()

        assertEquals(1, results.count { it is DetectionIngestResult.Created })
        assertEquals(7, results.count { it is DetectionIngestResult.DuplicateSkipped })
        assertEquals(1, detectionRepo.observePendingTransactions().first().size)
    }

    @Test
    fun flagsPossibleDuplicateAgainstConfirmedTransactionWithoutSilentDrop() = runTest {
        val foodCat = financeRepo.observeCategories().first().first { it.name == "Food & Dining" }.id
        financeRepo.createTransaction(
            FinanceTransactionDraft(TransactionType.EXPENSE, 25_000L, "INR", foodCat, "Cafe Latte", "", "UPI", "4821", fixedDate)
        )
        val cand = TransactionMessageParser.parse(
            rawText = "Paid ₹250 to Cafe Latte via UPI",
            detectionSource = DetectionSource.NOTIFICATION,
            sourceApp = "Google Pay",
            sourcePackage = "com.google.android.apps.nbu.paisa.user",
            receivedAtEpochMillis = fixedMillis,
            zoneId = ZoneOffset.UTC
        )!!
        val result = detectionRepo.ingestCandidate(cand)
        assertTrue(result is DetectionIngestResult.Created)
        assertNotNull((result as DetectionIngestResult.Created).duplicateHint)
    }

    @Test
    fun pendingLifecycleConfirmEditIgnoreAlreadyRecordedAndPausedWork() = runTest {
        // Disabled by default -> returns PausedOrDisabled
        val disabledResult = manager.processIncomingSms("VM-BANK", "Rs. 300 debited paid to Demo Mart", fixedMillis)
        assertTrue(disabledResult is DetectionIngestResult.PausedOrDisabled)

        // Enable SMS detection
        prefsStore.update { it.copy(smsDetectionEnabled = true, isPaused = false, notifyOnDetection = false) }
        val r1 = manager.processIncomingSms("VM-BANK", "Rs. 300 debited paid to Swiggy Ref 111222333", fixedMillis)
        val r2 = manager.processIncomingSms("VM-BANK", "Rs. 600 debited paid to Amazon Ref 444555666", fixedMillis)
        val r3 = manager.processIncomingSms("VM-BANK", "Rs. 200 debited paid to Metro Ref 777888999", fixedMillis)
        assertTrue(r1 is DetectionIngestResult.Created)
        assertTrue(r2 is DetectionIngestResult.Created)
        assertTrue(r3 is DetectionIngestResult.Created)

        val p1Id = (r1 as DetectionIngestResult.Created).pendingId
        val p2Id = (r2 as DetectionIngestResult.Created).pendingId
        val p3Id = (r3 as DetectionIngestResult.Created).pendingId

        // Pending candidates must NEVER pollute confirmed financial analytics!
        assertEquals(0, financeRepo.observeTransactions().first().size)

        // Edit & Confirm #1
        val foodCat = financeRepo.observeCategories().first().first { it.name == "Food & Dining" }.id
        val savedTxId = detectionRepo.confirmAndSave(
            p1Id,
            PendingConfirmationDraft(TransactionType.EXPENSE, 32_500L, foodCat, "Swiggy Edited", "UPI", fixedDate, "Lunch")
        )
        assertNotNull(savedTxId)

        // Ignore #2 & Already Recorded #3
        assertTrue(detectionRepo.ignorePending(p2Id))
        assertTrue(detectionRepo.markAlreadyRecorded(p3Id))

        assertEquals(0, detectionRepo.observePendingTransactions().first().size)
        val confirmed = financeRepo.observeTransactions().first()
        assertEquals(1, confirmed.size)
        assertEquals(32_500L, confirmed.first().amountMinor)
        assertEquals("Swiggy Edited", confirmed.first().merchant)

        val monthSummary = FinanceAnalyticsCalculator.calculateMonthSummary(
            YearMonth.from(fixedDate),
            confirmed,
            financeRepo.observeCategories().first(),
            emptyList()
        )
        assertEquals(32_500L, monthSummary.netExpenseMinor)

        // Pause detection blocks new ingestion
        prefsStore.update { it.copy(isPaused = true) }
        val paused = manager.processIncomingSms("VM-BANK", "Rs. 900 debited paid to Store", fixedMillis)
        assertTrue(paused is DetectionIngestResult.PausedOrDisabled)
    }

    @Test
    fun backupExcludesPendingAndDemoModeCleanupIsolatesPendingCandidates() = runTest {
        prefsStore.update { it.copy(smsDetectionEnabled = true, notifyOnDetection = false) }
        manager.processIncomingSms("VM-BANK", "Rs. 150 debited paid to Tea Stall", fixedMillis)
        assertEquals(1, db.pendingTransactionDao().countActivePendingGenuine())

        val demoManager = DemoDataManager(db, dateProvider)
        demoManager.loadDemoData()
        assertEquals(2, db.pendingTransactionDao().countDemoPending())

        // Backups contain zero pending/raw SMS records.
        val backupManager = LocalBackupManager(context, db, habitRepo, noOpScheduler, dateProvider)
        val json = com.habitvault.app.data.backup.BackupJsonCodec.encode(backupManager.buildBackupPayload())
        assertTrue(!json.contains("Tea Stall"))
        assertTrue(!json.contains("DEMO450REF1"))

        // Demo removal cleans ONLY demo pending candidates, preserving genuine pending candidate.
        demoManager.removeDemoData()
        assertEquals(0, db.pendingTransactionDao().countDemoPending())
        assertEquals(1, db.pendingTransactionDao().countActivePendingGenuine())
    }
}
