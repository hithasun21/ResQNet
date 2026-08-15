package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.PendingQueueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: PendingQueueEntity)

    @Delete
    suspend fun remove(entry: PendingQueueEntity)

    /** Priority-ordered DTN queue: HIGH priority first, then oldest. */
    @Query("""
        SELECT * FROM pending_queue 
        WHERE status = 'QUEUED' AND expiresAt > :now AND nextRetryAt <= :now
        ORDER BY priority DESC, createdAt ASC 
        LIMIT :limit
    """)
    suspend fun getReadyForRetry(now: Long, limit: Int = 10): List<PendingQueueEntity>

    @Query("SELECT COUNT(*) FROM pending_queue WHERE status = 'QUEUED'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE pending_queue SET retryCount = retryCount + 1, lastAttemptAt = :now, nextRetryAt = :nextRetry, status = :status WHERE messageId = :id")
    suspend fun updateRetry(id: String, now: Long, nextRetry: Long, status: String)

    @Query("UPDATE pending_queue SET status = 'DELIVERED' WHERE messageId = :id")
    suspend fun markDelivered(id: String)

    @Query("DELETE FROM pending_queue WHERE expiresAt < :now OR status IN ('DELIVERED', 'EXPIRED', 'FAILED')")
    suspend fun purgeExpired(now: Long)
}
