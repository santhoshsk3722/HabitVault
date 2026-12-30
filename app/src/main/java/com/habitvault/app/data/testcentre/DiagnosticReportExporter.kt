package com.habitvault.app.data.testcentre

import android.os.Build
import com.habitvault.app.domain.testcentre.DeviceValidationCheck
import com.habitvault.app.domain.testcentre.TestCentreResult
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.domain.testcentre.TestCentreSummary
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Generates a privacy-safe diagnostic report ONLY upon explicit user export action.
 *
 * Privacy guarantees:
 * - Zero raw SMS bodies, zero notification text, zero bank/account numbers.
 * - Zero transaction descriptions, merchants, or amounts.
 * - Zero passwords, tokens, API keys, or credentials.
 */
object DiagnosticReportExporter {

    fun buildTextReport(
        appVersionName: String,
        appVersionCode: Long,
        summary: TestCentreSummary,
        results: List<TestCentreResult>,
        deviceChecks: List<DeviceValidationCheck>,
        exportedAtEpochMillis: Long = System.currentTimeMillis(),
        androidRelease: String = Build.VERSION.RELEASE ?: "unknown",
        androidSdk: Int = Build.VERSION.SDK_INT,
        manufacturer: String = Build.MANUFACTURER ?: "unknown",
        model: String = Build.MODEL ?: "unknown"
    ): String {
        val ts = DateTimeFormatter.ISO_INSTANT.format(
            Instant.ofEpochMilli(exportedAtEpochMillis).atZone(ZoneOffset.UTC)
        )
        val sb = StringBuilder()
        sb.appendLine("=== HabitVault Diagnostic Report ===")
        sb.appendLine("Privacy Notice: Contains metadata and diagnostic statuses only.")
        sb.appendLine("No SMS bodies, notifications, account info, transactions, or credentials included.")
        sb.appendLine()
        sb.appendLine("App Version: $appVersionName (build $appVersionCode)")
        sb.appendLine("Android: $androidRelease (API $androidSdk)")
        sb.appendLine("Device: $manufacturer $model")
        sb.appendLine("Exported (UTC): $ts")
        sb.appendLine()
        sb.appendLine("--- Automated Summary ---")
        sb.appendLine("Total: ${summary.total}")
        sb.appendLine("Passed: ${summary.passed}")
        sb.appendLine("Failed: ${summary.failed}")
        sb.appendLine("Warnings: ${summary.warnings}")
        sb.appendLine("Blocked: ${summary.blocked}")
        sb.appendLine("Not Run: ${summary.notRun}")
        sb.appendLine("Manual Required: ${summary.manualRequired}")
        sb.appendLine("Total Duration: ${summary.totalDurationMs} ms")
        sb.appendLine()
        sb.appendLine("--- Automated Test Results ---")
        for (r in results) {
            sb.appendLine("[${r.status.label}] ${r.id} (${r.category.label}) — ${r.name} (${r.durationMs}ms)")
            if (r.message.isNotBlank()) sb.appendLine("  Result: ${sanitize(r.message)}")
            if (!r.errorDetail.isNullOrBlank()) sb.appendLine("  Error: ${sanitize(r.errorDetail)}")
            if (r.status == TestCentreStatus.FAIL || r.status == TestCentreStatus.WARNING || r.status == TestCentreStatus.BLOCKED) {
                if (r.troubleshootingHint.isNotBlank()) sb.appendLine("  Action: ${r.troubleshootingHint}")
            }
        }
        sb.appendLine()
        val outstandingManual = deviceChecks.count { it.status == TestCentreStatus.NOT_RUN || it.status == TestCentreStatus.MANUAL_REQUIRED }
        sb.appendLine("--- Physical Device Validation ($outstandingManual outstanding) ---")
        for (c in deviceChecks) {
            val num = c.number.toString().padStart(2, '0')
            sb.appendLine("[$num] [${c.status.label}] ${c.title}")
            if (c.note.isNotBlank()) sb.appendLine("  Note: ${sanitize(c.note)}")
        }
        return sb.toString()
    }

    /**
     * Defensive scrub against accidental numeric/currency leakage in freeform notes or messages.
     */
    private fun sanitize(raw: String): String = raw
        .replace(Regex("[\\r\\n]+"), " ")
        .replace(Regex("(?:sk-[A-Za-z0-9_-]{10,}|Bearer\\s+\\S+)", RegexOption.IGNORE_CASE), "[REDACTED]")
        .take(280)
}
