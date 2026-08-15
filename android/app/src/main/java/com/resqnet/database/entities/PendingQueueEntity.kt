package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * DTN store-and-forward queue entry.
 * Packets persist here until successfully transmitted or expired.
 */
@Entity(tableName = "pending_queue")
data class PendingQueueEntity(
    @PrimaryKey val messageId: String,
    val packetJson: String,
    val priority: Int,
    val retryCount: Int = 0,
    val maxRetries: Int = 10,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long,
    val lastAttemptAt: Long = 0,
    val nextRetryAt: Long = 0,
    val status: String = "QUEUED" // QUEUED, TRANSMITTING, DELIVERED, EXPIRED, FAILED
)
