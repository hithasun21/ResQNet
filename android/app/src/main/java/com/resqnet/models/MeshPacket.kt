package com.resqnet.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.util.UUID

/**
 * Core mesh packet model for MANET multi-hop forwarding and DTN store-and-forward.
 * Serializable to JSON for WiFi Direct sockets and FastAPI backend sync.
 */
@JsonClass(generateAdapter = true)
data class MeshPacket(
    @Json(name = "message_id") val messageId: String = UUID.randomUUID().toString(),
    @Json(name = "packet_type") val packetType: String = PacketType.SOS_ALERT.name,
    @Json(name = "timestamp") val timestamp: Long = System.currentTimeMillis(),
    @Json(name = "latitude") val latitude: Double = 0.0,
    @Json(name = "longitude") val longitude: Double = 0.0,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "hop_count") val hopCount: Int = 0,
    @Json(name = "ttl") val ttl: Int = 8,
    @Json(name = "priority") val priority: Int = PacketPriority.HIGH.level,
    @Json(name = "battery_level") val batteryLevel: Int = 100,
    @Json(name = "signal_strength") val signalStrength: Int = 0,
    @Json(name = "voice_detected") val voiceDetected: Boolean = false,
    @Json(name = "disaster_risk_score") val disasterRiskScore: Float = 0f,
    @Json(name = "payload_hash") val payloadHash: String = "",
    @Json(name = "origin_device_id") val originDeviceId: String = "",
    @Json(name = "silent_mode") val silentMode: Boolean = false,
    @Json(name = "accuracy_meters") val accuracyMeters: Float = 0f,
    @Json(name = "route_path") val routePath: List<String> = emptyList(),
    @Json(name = "disaster_type") val disasterType: String = "SOS",
    @Json(name = "ack_for_message_id") val ackForMessageId: String = "",
    @Json(name = "target_device_id") val targetDeviceId: String = ""
) {
    /** Returns true if packet can still be forwarded (TTL > 0). */
    fun canForward(): Boolean = ttl > 0 && hopCount < MAX_HOPS

    /** Creates relay copy with incremented hop count and decremented TTL. */
    fun forRelay(currentDeviceId: String): MeshPacket {
        val newRoute = routePath + currentDeviceId
        return copy(
            hopCount = hopCount + 1,
            ttl = ttl - 1,
            deviceId = currentDeviceId,
            routePath = newRoute
        )
    }

    fun priorityEnum(): PacketPriority = PacketPriority.fromLevel(priority)

    companion object {
        const val MAX_HOPS = 10
        const val DEFAULT_TTL = 8
    }
}
