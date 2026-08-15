package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for SOS alert packets stored locally before mesh/cloud transmission.
 */
@Entity(tableName = "sos_packets")
data class SOSPacketEntity(
    @PrimaryKey val messageId: String,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val deviceId: String,
    val hopCount: Int,
    val ttl: Int,
    val priority: Int,
    val batteryLevel: Int,
    val signalStrength: Int,
    val voiceDetected: Boolean,
    val disasterRiskScore: Float,
    val payloadHash: String,
    val transmissionStatus: String, // PENDING, SENT_MESH, SENT_CLOUD, FAILED, ACKNOWLEDGED
    val silentMode: Boolean = false,
    val accuracyMeters: Float = 0f,
    val routePathJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis()
)
