package com.habitvault.app.data.detection

import android.content.Context
import com.habitvault.app.domain.detection.DetectionIngestResult
import com.habitvault.app.domain.detection.DetectionSource
import com.habitvault.app.domain.detection.TransactionDetectionRepository
import com.habitvault.app.domain.detection.TransactionMessageParser
import java.time.ZoneId

/**
 * Coordinates local parsing, privacy filtering, deduplication, and notification alerting.
 * Raw message text never leaves memory and is never logged or persisted.
 */
class PendingTransactionManager(
    private val context: Context,
    private val preferencesStore: DetectionPreferencesStore,
    private val detectionRepository: TransactionDetectionRepository,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    suspend fun processIncomingSms(
        sender: String,
        body: String,
        timestampMillis: Long,
        isRealAndroidEvent: Boolean = false
    ): DetectionIngestResult {
        val prefs = preferencesStore.read()
        if (!prefs.isSmsActive) return DetectionIngestResult.PausedOrDisabled

        val candidate = TransactionMessageParser.parse(
            rawText = body,
            detectionSource = DetectionSource.SMS,
            sourceApp = formatSmsSourceLabel(sender),
            sourcePackage = sender.take(24),
            receivedAtEpochMillis = timestampMillis,
            zoneId = zoneIdProvider()
        )
        if (isRealAndroidEvent) {
            preferencesStore.recordRealSmsEvent(timestampMillis, parsed = candidate != null)
        }
        if (candidate == null) return DetectionIngestResult.FilteredOut

        val result = detectionRepository.ingestCandidate(candidate)
        if (result is DetectionIngestResult.Created && prefs.notifyOnDetection) {
            DetectionNotificationHelper.notifyCandidateReady(
                context = context,
                pendingId = result.pendingId,
                amountMinor = candidate.amountMinor,
                currencyCode = candidate.currencyCode,
                merchant = candidate.merchant,
                sourceApp = candidate.sourceApp
            )
        }
        return result
    }

    suspend fun processIncomingNotification(
        packageName: String,
        appDisplayName: String,
        title: String,
        text: String,
        timestampMillis: Long,
        isRealAndroidEvent: Boolean = false
    ): DetectionIngestResult {
        val prefs = preferencesStore.read()
        if (!prefs.isNotificationActive) return DetectionIngestResult.PausedOrDisabled
        if (packageName !in prefs.enabledNotificationPackages) return DetectionIngestResult.PausedOrDisabled

        val combined = "$title $text".trim()
        val candidate = TransactionMessageParser.parse(
            rawText = combined,
            detectionSource = DetectionSource.NOTIFICATION,
            sourceApp = appDisplayName,
            sourcePackage = packageName,
            receivedAtEpochMillis = timestampMillis,
            zoneId = zoneIdProvider()
        )
        if (isRealAndroidEvent) {
            preferencesStore.recordRealNotificationEvent(timestampMillis, parsed = candidate != null)
        }
        if (candidate == null) return DetectionIngestResult.FilteredOut

        val result = detectionRepository.ingestCandidate(candidate)
        if (result is DetectionIngestResult.Created && prefs.notifyOnDetection) {
            DetectionNotificationHelper.notifyCandidateReady(
                context = context,
                pendingId = result.pendingId,
                amountMinor = candidate.amountMinor,
                currencyCode = candidate.currencyCode,
                merchant = candidate.merchant,
                sourceApp = candidate.sourceApp
            )
        }
        return result
    }

    private fun formatSmsSourceLabel(sender: String): String {
        val clean = sender.replace(Regex("^[A-Za-z]{2}-"), "").trim()
        return if (clean.isNotEmpty()) "SMS ($clean)" else "Bank SMS"
    }
}
