package com.habitvault.app.data.detection

import androidx.room.withTransaction
import com.habitvault.app.data.finance.toDomain
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.PendingTransactionEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.domain.detection.DetectionConfidence
import com.habitvault.app.domain.detection.DetectionIngestResult
import com.habitvault.app.domain.detection.DetectionSource
import com.habitvault.app.domain.detection.DuplicateCheckResult
import com.habitvault.app.domain.detection.ParsedTransactionCandidate
import com.habitvault.app.domain.detection.PendingConfirmationDraft
import com.habitvault.app.domain.detection.PendingTransaction
import com.habitvault.app.domain.detection.PendingTransactionStatus
import com.habitvault.app.domain.detection.TransactionDeduplicator
import com.habitvault.app.domain.detection.TransactionDetectionRepository
import com.habitvault.app.domain.finance.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

fun PendingTransactionEntity.toDomain(): PendingTransaction = PendingTransaction(
    id = id,
    dedupKey = dedupKey,
    type = TransactionType.fromKey(type),
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    merchant = merchant,
    suggestedCategoryId = suggestedCategoryId,
    paymentMethod = paymentMethod,
    accountLast4 = accountLast4,
    referenceId = referenceId,
    detectionSource = DetectionSource.fromKey(detectionSource),
    sourceApp = sourceApp,
    sourcePackage = sourcePackage,
    confidence = DetectionConfidence.fromKey(confidence),
    duplicateHint = duplicateHint,
    occurredDate = LocalDate.ofEpochDay(occurredDateEpochDay),
    occurredAtEpochMillis = occurredAtEpochMillis,
    status = PendingTransactionStatus.fromKey(status),
    createdAtEpochMillis = createdAtEpochMillis,
    isDemo = isDemo
)

class TransactionDetectionRepositoryImpl(
    private val database: HabitVaultDatabase,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) : TransactionDetectionRepository {

    private val pendingDao = database.pendingTransactionDao()
    private val financeDao = database.financeDao()
    private val ingestMutex = Mutex()

    override fun observePendingTransactions(): Flow<List<PendingTransaction>> =
        pendingDao.observePending().map { list -> list.map { it.toDomain() } }

    override suspend fun ingestCandidate(candidate: ParsedTransactionCandidate): DetectionIngestResult =
        ingestMutex.withLock {
            database.withTransaction {
                val dedupKey = TransactionDeduplicator.buildDedupKey(candidate)
                val windowStart = candidate.occurredDate.minusDays(1).toEpochDay()
                val windowEnd = candidate.occurredDate.plusDays(1).toEpochDay()

                val existingPending = pendingDao.findInDateWindow(windowStart, windowEnd, isDemo = false)
                    .map { it.toDomain() }
                val existingConfirmed = financeDao.getGenuineTransactions()
                    .map { it.toDomain() }

                val dupCheck = TransactionDeduplicator.evaluate(
                    candidate = candidate,
                    dedupKey = dedupKey,
                    existingPending = existingPending,
                    existingConfirmed = existingConfirmed
                )
                if (dupCheck is DuplicateCheckResult.ExactDuplicate) {
                    return@withTransaction DetectionIngestResult.DuplicateSkipped
                }
                val duplicateHint = (dupCheck as? DuplicateCheckResult.PossibleDuplicate)?.hint

                val categories = financeDao.getGenuineCategories()
                val suggestedCategoryId = candidate.suggestedCategoryHint?.let { hint ->
                    categories.firstOrNull {
                        it.name.equals(hint, ignoreCase = true)
                    }?.id
                }

                val insertedId = pendingDao.insertIgnoreDuplicate(
                    PendingTransactionEntity(
                        dedupKey = dedupKey,
                        type = candidate.type.key,
                        amountMinor = candidate.amountMinor,
                        currencyCode = candidate.currencyCode,
                        merchant = candidate.merchant.trim(),
                        suggestedCategoryId = suggestedCategoryId,
                        paymentMethod = candidate.paymentMethod,
                        accountLast4 = candidate.accountLast4.take(4),
                        referenceId = candidate.referenceId,
                        detectionSource = candidate.detectionSource.key,
                        sourceApp = candidate.sourceApp,
                        sourcePackage = candidate.sourcePackage,
                        confidence = candidate.confidence.key,
                        duplicateHint = duplicateHint,
                        occurredDateEpochDay = candidate.occurredDate.toEpochDay(),
                        occurredAtEpochMillis = candidate.occurredAtEpochMillis,
                        status = PendingTransactionStatus.PENDING.key,
                        createdAtEpochMillis = nowEpochMillis(),
                        isDemo = false
                    )
                )
                if (insertedId == -1L) {
                    DetectionIngestResult.DuplicateSkipped
                } else {
                    DetectionIngestResult.Created(insertedId, duplicateHint)
                }
            }
        }

    override suspend fun confirmAndSave(
        pendingId: Long,
        confirmation: PendingConfirmationDraft
    ): Long? = database.withTransaction {
        val pending = pendingDao.getById(pendingId) ?: return@withTransaction null
        if (pending.status != PendingTransactionStatus.PENDING.key) return@withTransaction null
        require(confirmation.amountMinor > 0L) { "Amount must be positive." }

        val resolvedCategoryId = if (confirmation.type == TransactionType.TRANSFER) {
            null
        } else {
            confirmation.categoryId
        }
        val occurredAt = confirmation.occurredDate
            .atTime(12, 0)
            .atZone(zoneIdProvider())
            .toInstant()
            .toEpochMilli()

        val noteWithRef = buildList {
            if (confirmation.note.isNotBlank()) add(confirmation.note.trim())
            if (!pending.referenceId.isNullOrBlank()) add("Ref: ${pending.referenceId}")
        }.joinToString(" • ")

        val txId = financeDao.insertTransaction(
            TransactionEntity(
                type = confirmation.type.key,
                amountMinor = confirmation.amountMinor,
                currencyCode = pending.currencyCode,
                categoryId = resolvedCategoryId,
                merchant = confirmation.merchant.trim(),
                note = noteWithRef,
                paymentMethod = confirmation.paymentMethod.trim().ifEmpty { pending.paymentMethod },
                accountLast4 = pending.accountLast4,
                occurredDateEpochDay = confirmation.occurredDate.toEpochDay(),
                occurredAtEpochMillis = occurredAt,
                createdAtEpochMillis = nowEpochMillis(),
                isDemo = pending.isDemo
            )
        )
        pendingDao.updateStatus(pendingId, PendingTransactionStatus.CONFIRMED.key)
        txId
    }

    override suspend fun ignorePending(pendingId: Long): Boolean =
        pendingDao.updateStatus(pendingId, PendingTransactionStatus.IGNORED.key) > 0

    override suspend fun markAlreadyRecorded(pendingId: Long): Boolean =
        pendingDao.updateStatus(pendingId, PendingTransactionStatus.ALREADY_RECORDED.key) > 0

    override suspend fun clearAllPending(): Int =
        pendingDao.clearAllPendingGenuine()
}
