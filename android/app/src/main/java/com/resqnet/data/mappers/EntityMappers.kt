package com.resqnet.data.mappers

import com.resqnet.database.entities.SOSPacketEntity
import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.resqnet.models.PacketType
import com.resqnet.utils.PacketHasher
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

/** Maps between domain models, Room entities, and API DTOs. */
object EntityMappers {
    private val moshi = Moshi.Builder().build()
    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val routeAdapter = moshi.adapter<List<String>>(stringListType)

    fun meshPacketToEntity(packet: MeshPacket, status: String = "PENDING"): SOSPacketEntity =
        SOSPacketEntity(
            messageId = packet.messageId,
            timestamp = packet.timestamp,
            latitude = packet.latitude,
            longitude = packet.longitude,
            deviceId = packet.deviceId,
            hopCount = packet.hopCount,
            ttl = packet.ttl,
            priority = packet.priority,
            batteryLevel = packet.batteryLevel,
            signalStrength = packet.signalStrength,
            voiceDetected = packet.voiceDetected,
            disasterRiskScore = packet.disasterRiskScore,
            payloadHash = packet.payloadHash.ifEmpty { PacketHasher.hash(packet) },
            transmissionStatus = status,
            silentMode = packet.silentMode,
            accuracyMeters = packet.accuracyMeters,
            routePathJson = routeAdapter.toJson(packet.routePath)
        )

    fun entityToMeshPacket(entity: SOSPacketEntity): MeshPacket =
        MeshPacket(
            messageId = entity.messageId,
            packetType = PacketType.SOS_ALERT.name,
            timestamp = entity.timestamp,
            latitude = entity.latitude,
            longitude = entity.longitude,
            deviceId = entity.deviceId,
            hopCount = entity.hopCount,
            ttl = entity.ttl,
            priority = entity.priority,
            batteryLevel = entity.batteryLevel,
            signalStrength = entity.signalStrength,
            voiceDetected = entity.voiceDetected,
            disasterRiskScore = entity.disasterRiskScore,
            payloadHash = entity.payloadHash,
            silentMode = entity.silentMode,
            accuracyMeters = entity.accuracyMeters,
            routePath = try {
                routeAdapter.fromJson(entity.routePathJson) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        )
}
