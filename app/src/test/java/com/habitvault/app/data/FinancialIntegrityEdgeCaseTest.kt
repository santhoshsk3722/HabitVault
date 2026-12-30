package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.backup.BackupJsonCodec
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FinancialIntegrityEdgeCaseTest {

    private lateinit var db: HabitVaultDatabase
    private lateinit var financeRepo: FinanceRepositoryImpl

    @Before
    fun setUp() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HabitVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.financeDao().insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
        financeRepo = FinanceRepositoryImpl(db, nowEpochMillis = { 1_767_000_000_000L }, zoneIdProvider = { ZoneOffset.UTC })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun moneyFormatterRejectsOverflowInvalidDecimalsAndNegatives() {
        assertNull(MoneyFormatter.parseToMinorUnits("999999999999999999999999"))
        assertNull(MoneyFormatter.parseToMinorUnits("10.999"))
        assertNull(MoneyFormatter.parseToMinorUnits("-1.00"))
        assertNull(MoneyFormatter.parseToMinorUnits("0.00"))
        assertNull(MoneyFormatter.parseToMinorUnits("abc"))
        assertEquals(1L, MoneyFormatter.parseToMinorUnits("0.01"))
    }

    @Test
    fun recurringRepeatedResumePausedAndEditedFutureOnlyAreSafe() = runTest {
        val cats = financeRepo.observeCategories().first()
        val rent = cats.first { it.name == "Bills & Rent" }.id
        val start = LocalDate.of(2026, 10, 31)
        val today = LocalDate.of(2026, 12, 30)

        val id = financeRepo.createRecurringRule(
            RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Rent", 1_000_000L, "INR", rent, "UPI", RecurringFrequency.MONTHLY, 1, start)
        )
        // Simulate 5 repeated onResume sweeps
        val counts = (1..5).map { financeRepo.processDueRecurringRules(today) }
        assertEquals(listOf(2, 0, 0, 0, 0), counts) // Oct 31 + Nov 30 (clamped!)

        // Editing amount affects ONLY future occurrences, not historical generated transactions.
        financeRepo.updateRecurringRule(
            id,
            RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Rent Revised", 1_200_000L, "INR", rent, "UPI", RecurringFrequency.MONTHLY, 1, start)
        )
        val dec31 = financeRepo.processDueRecurringRules(LocalDate.of(2026, 12, 31))
        assertEquals(1, dec31)
        val allTx = financeRepo.observeTransactions().first().sortedBy { it.occurredDate }
        assertEquals(3, allTx.size)
        assertEquals(1_000_000L, allTx[0].amountMinor)
        assertEquals(1_000_000L, allTx[1].amountMinor)
        assertEquals(1_200_000L, allTx[2].amountMinor)

        // Paused rule never generates occurrences even when swept far ahead.
        financeRepo.updateRecurringRuleStatus(id, RecurringStatus.PAUSED)
        assertEquals(0, financeRepo.processDueRecurringRules(LocalDate.of(2027, 6, 30)))
        assertEquals(3, financeRepo.observeTransactions().first().size)
    }

    @Test
    fun recurringLeapYearYearlyRuleAndConcurrentSweepsPreventDuplicates() = runTest {
        val cats = financeRepo.observeCategories().first()
        val rent = cats.first { it.name == "Bills & Rent" }.id
        val leapStart = LocalDate.of(2024, 2, 29)

        financeRepo.createRecurringRule(
            RecurringRuleDraft(FinanceCategoryType.EXPENSE, "Leap Domain", 50_000L, "INR", rent, "UPI", RecurringFrequency.YEARLY, 1, leapStart)
        )

        // Concurrent sweeps on 2028-03-01 should generate 2024-02-29, 2025-02-28, 2026-02-28, 2027-02-28, 2028-02-29 (5 total, zero duplicates).
        val results = coroutineScope {
            (1..4).map {
                async(Dispatchers.IO) {
                    financeRepo.processDueRecurringRules(LocalDate.of(2028, 3, 1))
                }
            }.map { it.await() }
        }
        assertEquals(5, results.sum())
        val dates = financeRepo.observeTransactions().first().map { it.occurredDate }.sorted()
        assertEquals(
            listOf(
                LocalDate.of(2024, 2, 29),
                LocalDate.of(2025, 2, 28),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2027, 2, 28),
                LocalDate.of(2028, 2, 29)
            ),
            dates
        )
    }

    @Test
    fun backupCodecRejectsUnsupportedFutureDbSchemaVersion() {
        val futureJson = """
            {
              "format": "${com.habitvault.app.domain.backup.BackupPayload.FORMAT_ID}",
              "backupVersion": 1,
              "dbSchemaVersion": 99,
              "categories": [{"id": 1, "name": "Health", "sortOrder": 0}],
              "habits": [],
              "completions": []
            }
        """.trimIndent()
        val parsed = BackupJsonCodec.decodeAndValidate(futureJson)
        assertTrue(parsed is BackupParseResult.Failure)
        assertTrue((parsed as BackupParseResult.Failure).errorMessage.contains("Unsupported dbSchemaVersion"))
    }

    @Test
    fun financeCsvExporterEscapesValuesAndExcludesDemoRecords() {
        val cats = mapOf(1L to com.habitvault.app.domain.finance.FinanceCategory(1L, "Food, Drinks", FinanceCategoryType.EXPENSE, "flame", "coral", 0))
        val genuine = com.habitvault.app.domain.finance.FinanceTransaction(
            id = 1L, type = com.habitvault.app.domain.finance.TransactionType.EXPENSE, amountMinor = 45_050L,
            currencyCode = "INR", categoryId = 1L, merchant = "Cafe \"Bistro\"", note = "Tea, snacks",
            paymentMethod = "UPI", accountLast4 = "", occurredDate = LocalDate.of(2026, 12, 30),
            occurredAtEpochMillis = 100L, createdAtEpochMillis = 100L, isDemo = false
        )
        val demo = genuine.copy(id = 2L, merchant = "Demo Merchant", isDemo = true)
        val csv = com.habitvault.app.domain.finance.FinanceCsvExporter.exportTransactionsCsv(listOf(genuine, demo), cats)
        assertTrue(csv.contains("Date,Type,Amount,Currency,Category,Merchant,Payment Method,Note"))
        assertTrue(csv.contains("2026-12-30,Expense,450.50,INR,\"Food, Drinks\",\"Cafe \"\"Bistro\"\"\",UPI,\"Tea, snacks\""))
        assertTrue(!csv.contains("Demo Merchant"))
    }

    @Test
    fun dailyReflectionStorePersistsMoodAndNotePerDate() {
        val store = com.habitvault.app.data.settings.DailyReflectionStore(ApplicationProvider.getApplicationContext())
        val d1 = LocalDate.of(2026, 12, 30)
        val d2 = LocalDate.of(2026, 12, 31)
        store.save(d1, com.habitvault.app.data.settings.DailyMood.FOCUSED, "Completed deep work")
        val loaded1 = store.load(d1)
        val loaded2 = store.load(d2)
        assertEquals(com.habitvault.app.data.settings.DailyMood.FOCUSED, loaded1.mood)
        assertEquals("Completed deep work", loaded1.note)
        assertNull(loaded2.mood)
        assertEquals("", loaded2.note)
    }
}
