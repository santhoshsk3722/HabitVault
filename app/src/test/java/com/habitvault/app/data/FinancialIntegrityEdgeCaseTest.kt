package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.finance.FinanceRepositoryImpl
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
