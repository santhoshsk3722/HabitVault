package com.habitvault.app.domain.detection

import com.habitvault.app.domain.finance.TransactionType
import java.time.LocalDate

enum class DetectionSource(val key: String, val label: String) {
    SMS("SMS", "SMS"),
    NOTIFICATION("NOTIFICATION", "Notification");

    companion object {
        fun fromKey(key: String): DetectionSource =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NOTIFICATION
    }
}

enum class DetectionConfidence(val key: String, val label: String) {
    HIGH("HIGH", "High confidence"),
    MEDIUM("MEDIUM", "Medium confidence"),
    LOW("LOW", "Low confidence");

    companion object {
        fun fromKey(key: String): DetectionConfidence =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MEDIUM
    }
}

enum class PendingTransactionStatus(val key: String) {
    PENDING("PENDING"),
    CONFIRMED("CONFIRMED"),
    IGNORED("IGNORED"),
    ALREADY_RECORDED("ALREADY_RECORDED");

    companion object {
        fun fromKey(key: String): PendingTransactionStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: PENDING
    }
}

data class SupportedPaymentApp(
    val packageName: String,
    val displayName: String,
    val defaultEnabled: Boolean = true
)

val SUPPORTED_PAYMENT_APPS: List<SupportedPaymentApp> = listOf(
    SupportedPaymentApp("com.phonepe.app", "PhonePe"),
    SupportedPaymentApp("com.google.android.apps.nbu.paisa.user", "Google Pay"),
    SupportedPaymentApp("net.one97.paytm", "Paytm"),
    SupportedPaymentApp("in.org.npci.upiapp", "BHIM"),
    SupportedPaymentApp("in.amazon.mShop.android.shopping", "Amazon Pay"),
    SupportedPaymentApp("com.dreamplug.androidapp", "CRED"),
    SupportedPaymentApp("com.snapwork.hdfc", "HDFC Bank"),
    SupportedPaymentApp("com.csam.icici.bank.imobile", "iMobile Pay (ICICI)"),
    SupportedPaymentApp("com.sbi.lotusintouch", "YONO SBI"),
    SupportedPaymentApp("com.axis.mobile", "Axis Mobile"),
    SupportedPaymentApp("com.msf.kbank.mobile", "Kotak Bank")
)

data class ParsedTransactionCandidate(
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val merchant: String,
    val suggestedCategoryHint: String?,
    val paymentMethod: String,
    val accountLast4: String,
    val referenceId: String?,
    val detectionSource: DetectionSource,
    val sourceApp: String,
    val sourcePackage: String,
    val confidence: DetectionConfidence,
    val occurredDate: LocalDate,
    val occurredAtEpochMillis: Long
)

data class PendingTransaction(
    val id: Long,
    val dedupKey: String,
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val merchant: String,
    val suggestedCategoryId: Long?,
    val paymentMethod: String,
    val accountLast4: String,
    val referenceId: String?,
    val detectionSource: DetectionSource,
    val sourceApp: String,
    val sourcePackage: String,
    val confidence: DetectionConfidence,
    val duplicateHint: String?,
    val occurredDate: LocalDate,
    val occurredAtEpochMillis: Long,
    val status: PendingTransactionStatus,
    val createdAtEpochMillis: Long,
    val isDemo: Boolean = false
)

data class PendingConfirmationDraft(
    val type: TransactionType,
    val amountMinor: Long,
    val categoryId: Long?,
    val merchant: String,
    val paymentMethod: String,
    val occurredDate: LocalDate,
    val note: String = ""
)

sealed interface DetectionIngestResult {
    data class Created(val pendingId: Long, val duplicateHint: String?) : DetectionIngestResult
    data object FilteredOut : DetectionIngestResult
    data object DuplicateSkipped : DetectionIngestResult
    data object PausedOrDisabled : DetectionIngestResult
}
