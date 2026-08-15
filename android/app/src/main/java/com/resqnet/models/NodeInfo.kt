package com.resqnet.models

/**
 * Represents a discovered mesh peer node (WiFi Direct or BLE).
 */
data class NodeInfo(
    val deviceId: String,
    val deviceName: String,
    val macAddress: String = "",
    val isGateway: Boolean = false,
    val signalStrength: Int = 0,
    val lastSeenTimestamp: Long = System.currentTimeMillis(),
    val reliabilityScore: Float = 1.0f,
    val hopDistance: Int = 1
)
