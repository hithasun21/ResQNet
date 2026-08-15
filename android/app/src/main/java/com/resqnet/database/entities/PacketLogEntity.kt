package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Packet delivery analytics log for network monitoring and dashboard sync.
 */
@Entity(tableName = "packet_logs")
data class PacketLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String,
    val eventType: String, // SENT, RECEIVED, RELAYED, DROPPED, DUPLICATE, EXPIRED, ACK
    val reason: String = "",
    val hopCount: Int = 0,
    val targetDeviceId: String = "",
    val signalStrength: Int = 0,
    val retryCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val syncedToCloud: Boolean = false
)
