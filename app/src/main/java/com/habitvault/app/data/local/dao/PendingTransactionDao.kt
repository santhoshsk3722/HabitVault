package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.PendingTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingTransactionDao {
    @Query("SELECT * FROM pending_transactions WHERE status = 'PENDING' ORDER BY occurred_at_epoch_millis DESC, id DESC")
    fun observePending(): Flow<List<PendingTransactionEntity>>

    @Query("SELECT * FROM pending_transactions ORDER BY occurred_at_epoch_millis DESC, id DESC")
    fun observeAll(): Flow<List<PendingTransactionEntity>>

    @Query("SELECT * FROM pending_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PendingTransactionEntity?

    @Query("SELECT * FROM pending_transactions WHERE dedup_key = :dedupKey LIMIT 1")
    suspend fun getByDedupKey(dedupKey: String): PendingTransactionEntity?

    @Query("SELECT * FROM pending_transactions WHERE is_demo = :isDemo AND status IN ('PENDING', 'CONFIRMED', 'ALREADY_RECORDED') AND occurred_date_epoch_day BETWEEN :startDay AND :endDay")
    suspend fun findInDateWindow(
        startDay: Long,
        endDay: Long,
        isDemo: Boolean = false
    ): List<PendingTransactionEntity>

    @Query("SELECT * FROM pending_transactions WHERE reference_id = :refId AND is_demo = :isDemo LIMIT 1")
    suspend fun findByReferenceId(refId: String, isDemo: Boolean = false): PendingTransactionEntity?

    @Query("SELECT COUNT(*) FROM pending_transactions WHERE status = 'PENDING' AND is_demo = 0")
    suspend fun countActivePendingGenuine(): Int

    @Query("SELECT COUNT(*) FROM pending_transactions WHERE is_demo = 1")
    suspend fun countDemoPending(): Int

    /**
     * Inserts a candidate safely. Returns -1L on unique `dedup_key` collision so concurrent
     * SMS + notification deliveries can never create duplicate pending rows.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicate(entity: PendingTransactionEntity): Long

    @Update
    suspend fun update(entity: PendingTransactionEntity): Int

    @Query("UPDATE pending_transactions SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String): Int

    @Query("DELETE FROM pending_transactions WHERE status = 'PENDING' AND is_demo = 0")
    suspend fun clearAllPendingGenuine(): Int

    @Query("DELETE FROM pending_transactions WHERE is_demo = 1")
    suspend fun deleteDemoPending(): Int

    @Query("DELETE FROM pending_transactions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM pending_transactions")
    suspend fun deleteAll()
}
