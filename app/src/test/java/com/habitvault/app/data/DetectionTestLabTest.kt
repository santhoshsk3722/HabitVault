package com.habitvault.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.detection.DetectionPreferencesStore
import com.habitvault.app.data.detection.DetectionTestLabEngine
import com.habitvault.app.data.detection.TestLabStatus
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DetectionTestLabTest {

    @Test
    fun allTestLabScenariosPassAndNeverTouchRealDatabaseOrDiagnostics() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val realDb = HabitVaultDatabase.create(context)
        val prefsStore = DetectionPreferencesStore(context)
        prefsStore.save(DetectionPreferences())

        try {
            val todayDay = LocalDate.of(2026, 12, 30).toEpochDay()
            val realTxId = realDb.financeDao().insertTransaction(
                TransactionEntity(
                    type = "EXPENSE",
                    amountMinor = 12_300L,
                    merchant = "Real Personal Coffee",
                    occurredDateEpochDay = todayDay,
                    occurredAtEpochMillis = 1_767_000_000_000L,
                    createdAtEpochMillis = 1_767_000_000_000L,
                    isDemo = false
                )
            )
            assertTrue(realTxId > 0L)

            val engine = DetectionTestLabEngine(context)
            val (results, summary) = engine.runAll()

            val failures = results.filter { it.status == TestLabStatus.FAILED }
                .joinToString("\n") { "${it.testCase.id}: ${it.message}" }
            assertEquals("Expected all Test Lab cases to pass:\n$failures", 0, summary.failed)
            assertEquals(0, summary.skipped)
            assertEquals(engine.catalog.size, summary.passed)

            // Hard isolation proof: real database MUST remain completely untouched.
            val realTxs = realDb.financeDao().getAllTransactions()
            assertEquals(1, realTxs.size)
            assertEquals("Real Personal Coffee", realTxs.first().merchant)
            assertEquals(0, realDb.pendingTransactionDao().countActivePendingGenuine())
            assertEquals(0, realDb.pendingTransactionDao().countDemoPending())

            // Diagnostics proof: simulated tests NEVER set real Android event timestamps.
            val afterPrefs = prefsStore.read()
            assertNull(afterPrefs.lastRealSmsEventEpochMillis)
            assertNull(afterPrefs.lastRealNotificationEventEpochMillis)
            assertNull(afterPrefs.lastRealParsedEpochMillis)
        } finally {
            realDb.close()
        }
    }
}
