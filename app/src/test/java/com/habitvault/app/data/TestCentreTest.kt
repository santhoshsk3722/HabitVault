package com.habitvault.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.detection.DetectionTestLabEngine
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.data.testcentre.DeviceValidationStore
import com.habitvault.app.data.testcentre.DiagnosticReportExporter
import com.habitvault.app.data.testcentre.TestCentreEngine
import com.habitvault.app.data.update.DownloadOutcome
import com.habitvault.app.data.update.ReleaseApiClient
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.domain.update.GitHubReleaseAsset
import com.habitvault.app.domain.update.ReleaseCheckResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TestCentreTest {

    @Test
    fun allAutomatedDiagnosticsRunIsolatedWithoutMutatingRealDatabase() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val realDb = HabitVaultDatabase.create(context)
        try {
            realDb.financeDao().insertTransaction(
                TransactionEntity(
                    type = "EXPENSE",
                    amountMinor = 55_000L,
                    merchant = "Genuine User Entry",
                    occurredDateEpochDay = LocalDate.of(2026, 12, 30).toEpochDay(),
                    occurredAtEpochMillis = 1_767_000_000_000L,
                    createdAtEpochMillis = 1_767_000_000_000L,
                    isDemo = false
                )
            )
            val fakeUpdateClient = object : ReleaseApiClient {
                override fun fetchLatestRelease(installedVersionName: String): ReleaseCheckResult =
                    ReleaseCheckResult.UpToDate("v0.37.1")
                override fun downloadApk(asset: GitHubReleaseAsset, destinationDir: File, onProgress: (Int) -> Unit): DownloadOutcome =
                    DownloadOutcome.Failure("Not used", isTransient = false)
            }
            val engine = TestCentreEngine(
                context = context,
                realDatabase = realDb,
                detectionLabEngine = DetectionTestLabEngine(context),
                releaseApiClient = fakeUpdateClient,
                installedVersionProvider = { "0.37.1" to 37001L }
            )
            val results = engine.catalog.map { engine.runCase(it) }
            val failed = results.filter { it.status == TestCentreStatus.FAIL }
            assertEquals("Unexpected failures: ${failed.joinToString { "${it.id}: ${it.message}" }}", 0, failed.size)
            assertTrue(results.first { it.id == "H2" }.status == TestCentreStatus.PASS)

            // Confirm strict isolation: real DB still has exactly 1 genuine tx and 0 pending rows.
            val txs = realDb.financeDao().getAllTransactions()
            assertEquals(1, txs.size)
            assertEquals("Genuine User Entry", txs.first().merchant)
            assertEquals(0, realDb.pendingTransactionDao().countActivePendingGenuine())
        } finally {
            realDb.close()
        }
    }

    @Test
    fun deviceValidationStoreStartsNotRunPersistsUpdatesAndResets() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = DeviceValidationStore(context)
        store.resetAll()
        assertEquals(23, store.readAll().size)
        assertTrue(store.readAll().all { it.status == TestCentreStatus.NOT_RUN })

        store.updateStatus("dv_01", TestCentreStatus.PASS, "Installed cleanly")
        val reloaded = DeviceValidationStore(context).readAll()
        assertEquals(TestCentreStatus.PASS, reloaded.first { it.id == "dv_01" }.status)
        assertEquals(TestCentreStatus.NOT_RUN, reloaded.first { it.id == "dv_02" }.status)

        store.resetAll()
        assertTrue(store.readAll().all { it.status == TestCentreStatus.NOT_RUN })
    }

    @Test
    fun diagnosticReportExporterRedactsCredentialsAndContainsMetadataOnly() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = DeviceValidationStore(context)
        val realDb = HabitVaultDatabase.create(context)
        try {
            val engine = TestCentreEngine(context, realDb, DetectionTestLabEngine(context))
            val results = engine.initialResults().mapIndexed { i, r ->
                if (i == 0) r.copy(status = TestCentreStatus.FAIL, errorDetail = "Token sk-1234567890abcdef leaked") else r
            }
            val report = DiagnosticReportExporter.buildTextReport(
                appVersionName = "0.37.1",
                appVersionCode = 37001L,
                summary = engine.summarize(results),
                results = results,
                deviceChecks = store.readAll(),
                androidRelease = "16",
                androidSdk = 36,
                manufacturer = "samsung",
                model = "SM-S921B"
            )
            assertTrue(report.contains("0.37.1 (build 37001)"))
            assertTrue(report.contains("samsung SM-S921B"))
            assertTrue(report.contains("[REDACTED]"))
            assertFalse(report.contains("sk-1234567890abcdef"))
        } finally {
            realDb.close()
        }
    }
}
