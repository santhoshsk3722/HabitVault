package com.habitvault.app.domain.detection

import com.habitvault.app.domain.finance.FinanceTransaction
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

sealed interface DuplicateCheckResult {
    data object Unique : DuplicateCheckResult
    data class ExactDuplicate(val reason: String) : DuplicateCheckResult
    data class PossibleDuplicate(val hint: String) : DuplicateCheckResult
}

object TransactionDeduplicator {

    /**
     * Generates a deterministic SHA-256 deduplication key without storing any raw message content.
     * - When a reference/UTR exists, key uses `(currency, amount, reference)` so SMS and UPI app
     *   notifications for the same payment collide strictly.
     * - Otherwise falls back to `(type, currency, amount, normalizedMerchant, epochDay)`.
     */
    fun buildDedupKey(candidate: ParsedTransactionCandidate): String {
        val raw = if (!candidate.referenceId.isNullOrBlank()) {
            "ref|${candidate.currencyCode.uppercase(Locale.US)}|${candidate.amountMinor}|${normalizeToken(candidate.referenceId)}"
        } else {
            "bkt|${candidate.type.key}|${candidate.currencyCode.uppercase(Locale.US)}|${candidate.amountMinor}|${normalizeMerchant(candidate.merchant)}|${candidate.occurredDate.toEpochDay()}"
        }
        return sha256Hex(raw)
    }

    /**
     * Checks a new [candidate] against existing confirmed transactions and existing pending records.
     * Conservative rule: never silently discard uncertain matches — surface them with a warning hint.
     */
    fun evaluate(
        candidate: ParsedTransactionCandidate,
        dedupKey: String,
        existingPending: List<PendingTransaction>,
        existingConfirmed: List<FinanceTransaction>
    ): DuplicateCheckResult {
        if (existingPending.any { it.dedupKey == dedupKey }) {
            return DuplicateCheckResult.ExactDuplicate("Matching pending candidate already exists.")
        }
        if (!candidate.referenceId.isNullOrBlank()) {
            val normRef = normalizeToken(candidate.referenceId)
            val pendingRefHit = existingPending.firstOrNull {
                !it.referenceId.isNullOrBlank() &&
                    normalizeToken(it.referenceId) == normRef &&
                    it.amountMinor == candidate.amountMinor
            }
            if (pendingRefHit != null) {
                return DuplicateCheckResult.ExactDuplicate("Same reference ID already detected.")
            }
            val confirmedRefHit = existingConfirmed.firstOrNull {
                it.amountMinor == candidate.amountMinor &&
                    it.note.lowercase(Locale.US).contains(normRef)
            }
            if (confirmedRefHit != null) {
                return DuplicateCheckResult.ExactDuplicate("Reference already exists in Money Vault.")
            }
        }

        val candMerchant = normalizeMerchant(candidate.merchant)
        // Cross-source check against pending rows within ±1 day with same amount & similar merchant.
        val similarPending = existingPending.firstOrNull { other ->
            other.amountMinor == candidate.amountMinor &&
                other.type == candidate.type &&
                abs(other.occurredDate.toEpochDay() - candidate.occurredDate.toEpochDay()) <= 1L &&
                other.detectionSource != candidate.detectionSource &&
                merchantsLookSimilar(candMerchant, normalizeMerchant(other.merchant))
        }
        if (similarPending != null) {
            return DuplicateCheckResult.ExactDuplicate(
                "Cross-source match with ${similarPending.sourceApp} ${similarPending.detectionSource.label}."
            )
        }

        // Check confirmed ledger for exact or possible duplicate (conservative: flag as possible).
        val confirmedHit = existingConfirmed.firstOrNull { tx ->
            tx.amountMinor == candidate.amountMinor &&
                tx.type == candidate.type &&
                abs(tx.occurredDate.toEpochDay() - candidate.occurredDate.toEpochDay()) <= 1L
        }
        if (confirmedHit != null) {
            val sameMerchant = merchantsLookSimilar(candMerchant, normalizeMerchant(confirmedHit.merchant))
            val sameLast4 = candidate.accountLast4.isNotEmpty() &&
                confirmedHit.accountLast4.isNotEmpty() &&
                candidate.accountLast4 == confirmedHit.accountLast4
            return if (sameMerchant || sameLast4) {
                DuplicateCheckResult.PossibleDuplicate(
                    "Possible duplicate of ${confirmedHit.merchant.ifBlank { confirmedHit.type.label }} on ${confirmedHit.occurredDate}."
                )
            } else {
                DuplicateCheckResult.PossibleDuplicate(
                    "Similar ${candidate.currencyCode} amount already recorded on ${confirmedHit.occurredDate}."
                )
            }
        }

        return DuplicateCheckResult.Unique
    }

    internal fun normalizeMerchant(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .take(24)

    private fun normalizeToken(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun merchantsLookSimilar(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || (a.length >= 4 && b.contains(a)) || (b.length >= 4 && a.contains(b))
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (byte in digest) {
            sb.append(String.format(Locale.US, "%02x", byte))
        }
        return sb.toString()
    }
}
