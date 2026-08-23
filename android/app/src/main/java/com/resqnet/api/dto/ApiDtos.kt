package com.resqnet.api.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * DTOs compatible with FastAPI backend and React/Leaflet dashboard.
 *
 * SOS payload intentionally contains only the information required
 * for emergency communication and mesh forwarding.
 */

@JsonClass(generateAdapter = true)
data class SendSOSRequest(
    @Json(name = "message_id")
    val messageId: String,

    @Json(name = "disaster_type")
    val disasterType: String,

    @Json(name = "priority")
    val priority: Int,

    @Json(name = "timestamp")
    val timestamp: Long,

    @Json(name = "voice_detected")
    val voiceDetected: Boolean,

    @Json(name = "ttl")
    val ttl: Int,

    @Json(name = "hop_count")
    val hopCount: Int,

    @Json(name = "location")
    val location: LocationDto
)

@JsonClass(generateAdapter = true)
data class LocationDto(
    @Json(name = "latitude")
    val latitude: Double,

    @Json(name = "longitude")
    val longitude: Double
)

@JsonClass(generateAdapter = true)
data class SendSOSResponse(
    @Json(name = "success")
    val success: Boolean,

    @Json(name = "ack_id")
    val ackId: String?,

    @Json(name = "message")
    val message: String?
)

@JsonClass(generateAdapter = true)
data class SyncPacketsRequest(
    @Json(name = "device_id")
    val deviceId: String,

    @Json(name = "packets")
    val packets: List<SendSOSRequest>
)

@JsonClass(generateAdapter = true)
data class AcknowledgementResponse(
    @Json(name = "message_id")
    val messageId: String,

    @Json(name = "acknowledged")
    val acknowledged: Boolean,

    @Json(name = "rescue_unit_id")
    val rescueUnitId: String?,

    @Json(name = "eta_minutes")
    val etaMinutes: Int?
)

@JsonClass(generateAdapter = true)
data class AnalyticsUploadRequest(
    @Json(name = "device_id")
    val deviceId: String,

    @Json(name = "logs")
    val logs: List<AnalyticsLogDto>,

    @Json(name = "mesh_stats")
    val meshStats: MeshStatsDto?
)

@JsonClass(generateAdapter = true)
data class AnalyticsLogDto(
    @Json(name = "message_id")
    val messageId: String,

    @Json(name = "event_type")
    val eventType: String,

    @Json(name = "reason")
    val reason: String,

    @Json(name = "hop_count")
    val hopCount: Int,

    @Json(name = "timestamp")
    val timestamp: Long
)

@JsonClass(generateAdapter = true)
data class MeshStatsDto(
    @Json(name = "peer_count")
    val peerCount: Int,

    @Json(name = "packets_sent")
    val packetsSent: Int,

    @Json(name = "packets_dropped")
    val packetsDropped: Int,

    @Json(name = "avg_reliability")
    val avgReliability: Float
)

@JsonClass(generateAdapter = true)
data class DisasterContextRequest(
    @Json(name = "latitude")
    val latitude: Double,

    @Json(name = "longitude")
    val longitude: Double,

    @Json(name = "device_id")
    val deviceId: String,

    @Json(name = "radius_km")
    val radiusKm: Float = 5f
)

@JsonClass(generateAdapter = true)
data class DisasterContextResponse(
    @Json(name = "risk_score")
    val riskScore: Float,

    @Json(name = "flood_risk")
    val floodRisk: Float?,

    @Json(name = "landslide_risk")
    val landslideRisk: Float?,

    @Json(name = "satellite_metadata")
    val satelliteMetadata: Map<String, Any>?
)