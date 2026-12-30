package com.habitvault.app.domain.detection

import kotlinx.coroutines.flow.Flow

interface TransactionDetectionRepository {
    fun observePendingTransactions(): Flow<List<PendingTransaction>>
    suspend fun ingestCandidate(candidate: ParsedTransactionCandidate): DetectionIngestResult
    suspend fun confirmAndSave(pendingId: Long, confirmation: PendingConfirmationDraft): Long?
    suspend fun ignorePending(pendingId: Long): Boolean
    suspend fun markAlreadyRecorded(pendingId: Long): Boolean
    suspend fun clearAllPending(): Int
}
