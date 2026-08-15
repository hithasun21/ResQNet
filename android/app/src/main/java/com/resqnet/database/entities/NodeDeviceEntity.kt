package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Discovered mesh peer nodes persisted for reliability scoring. */
@Entity(tableName = "node_devices")
data class NodeDeviceEntity(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val macAddress: String,
    val isGateway: Boolean,
    val signalStrength: Int,
    val reliabilityScore: Float,
    val lastSeenTimestamp: Long,
    val totalPacketsRelayed: Int = 0,
    val totalPacketsDropped: Int = 0
)
