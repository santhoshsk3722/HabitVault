package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Isolated staging table for unconfirmed transaction candidates detected from SMS or notifications.
 *
 * Privacy guarantee: Raw SMS bodies and raw notification contents are NEVER stored here.
 * Only minimal parsed fields and a one-way SHA-256 [dedupKey] are persisted.
 */
@Entity(
    tableName = "pending_transactions",
    indices = [
        Index(value = ["dedup_key"], unique = true),
        Index(value = ["status"]),
        Index(value = ["occurred_date_epoch_day"]),
        Index(value = ["reference_id"]),
        Index(value = ["is_demo"])
    ]
)
data class PendingTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** Unique deterministic key (reference-based or rounded amount+merchant+day bucket hash). */
    @ColumnInfo(name = "dedup_key") val dedupKey: String,
    /** INCOME, EXPENSE, REFUND, TRANSFER */
    val type: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    val merchant: String = "",
    @ColumnInfo(name = "suggested_category_id") val suggestedCategoryId: Long? = null,
    @ColumnInfo(name = "payment_method") val paymentMethod: String = "UPI",
    @ColumnInfo(name = "account_last4") val accountLast4: String = "",
    @ColumnInfo(name = "reference_id") val referenceId: String? = null,
    /** SMS or NOTIFICATION */
    @ColumnInfo(name = "detection_source") val detectionSource: String,
    /** Human-readable app/sender label (e.g. "PhonePe", "Bank SMS"). */
    @ColumnInfo(name = "source_app") val sourceApp: String,
    /** Source package name (notifications) or normalized sender ID (SMS). */
    @ColumnInfo(name = "source_package") val sourcePackage: String = "",
    /** HIGH, MEDIUM, LOW */
    val confidence: String = "MEDIUM",
    /** Optional non-sensitive warning (e.g. "Possible duplicate of existing transaction"). */
    @ColumnInfo(name = "duplicate_hint") val duplicateHint: String? = null,
    @ColumnInfo(name = "occurred_date_epoch_day") val occurredDateEpochDay: Long,
    @ColumnInfo(name = "occurred_at_epoch_millis") val occurredAtEpochMillis: Long,
    /** PENDING, CONFIRMED, IGNORED, ALREADY_RECORDED */
    val status: String = "PENDING",
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)
