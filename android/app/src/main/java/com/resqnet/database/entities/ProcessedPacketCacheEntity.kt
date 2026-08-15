package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Duplicate packet suppression cache (message ID + hash). */
@Entity(tableName = "processed_packet_cache")
data class ProcessedPacketCacheEntity(
    @PrimaryKey val messageId: String,
    val payloadHash: String,
    val processedAt: Long = System.currentTimeMillis()
)
