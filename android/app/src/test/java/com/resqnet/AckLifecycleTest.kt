package com.resqnet

import com.resqnet.api.ApiClient
import com.resqnet.api.dto.SendSOSResponse
import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.resqnet.models.PacketType
import com.resqnet.utils.PacketHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AckLifecycleTest {

    private val moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)
    private val sosResponseAdapter = moshi.adapter(SendSOSResponse::class.java)

    @Test
    fun ackPacketSerializesAndPreservesOriginalMessageId() {
        val originalSosId = "sos-uuid-1234"
        val ack = MeshPacket(
            messageId = "ack-uuid-5678",
            packetType = PacketType.ACKNOWLEDGEMENT.name,
            timestamp = 1700000000000L,
            deviceId = "gateway-B",
            originDeviceId = "gateway-B",
            hopCount = 0,
            ttl = MeshPacket.DEFAULT_TTL,
            priority = PacketPriority.HIGH.level,
            routePath = listOf("gateway-B"),
            ackForMessageId = originalSosId,
            targetDeviceId = "origin-A"
        ).let { it.copy(payloadHash = PacketHasher.hash(it)) }

        val json = packetAdapter.toJson(ack)
        val decoded = packetAdapter.fromJson(json)!!

        assertEquals(PacketType.ACKNOWLEDGEMENT.name, decoded.packetType)
        assertEquals("ack-uuid-5678", decoded.messageId)
        assertEquals(originalSosId, decoded.ackForMessageId)
        assertEquals("origin-A", decoded.targetDeviceId)
        assertEquals(listOf("gateway-B"), decoded.routePath)
    }

    @Test
    fun legacySosJsonWithoutAckFieldsDeserializesSafely() {
        val legacyJson = """
            {
              "message_id": "legacy-sos-1",
              "packet_type": "SOS_ALERT",
              "timestamp": 1700000000000,
              "latitude": 12.97,
              "longitude": 77.59,
              "device_id": "origin-A",
              "origin_device_id": "origin-A",
              "hop_count": 0,
              "ttl": 8,
              "priority": 3,
              "route_path": ["origin-A"],
              "disaster_type": "FLOOD"
            }
        """.trimIndent()

        val decoded = packetAdapter.fromJson(legacyJson)!!
        assertEquals("legacy-sos-1", decoded.messageId)
        assertEquals("", decoded.ackForMessageId)
        assertEquals("", decoded.targetDeviceId)
    }

    @Test
    fun ackHashDoesNotCollideWithSosHash() {
        val sos = MeshPacket(
            messageId = "sos-123",
            packetType = PacketType.SOS_ALERT.name,
            timestamp = 1700000000000L,
            deviceId = "origin-A",
            originDeviceId = "origin-A"
        )
        val ack = MeshPacket(
            messageId = "ack-456",
            packetType = PacketType.ACKNOWLEDGEMENT.name,
            timestamp = 1700000000000L,
            deviceId = "gateway-B",
            originDeviceId = "gateway-B",
            ackForMessageId = sos.messageId,
            targetDeviceId = "origin-A"
        )

        assertNotEquals(PacketHasher.hash(sos), PacketHasher.hash(ack))
    }

    @Test
    fun ackRelayPreservesTargetAndOriginalSosId() {
        val ack = MeshPacket(
            messageId = "ack-789",
            packetType = PacketType.ACKNOWLEDGEMENT.name,
            deviceId = "gateway-B",
            originDeviceId = "gateway-B",
            hopCount = 0,
            ttl = 8,
            routePath = listOf("gateway-B"),
            ackForMessageId = "sos-123",
            targetDeviceId = "origin-A"
        )

        val relayed = ack.forRelay("relay-R")
        assertEquals(1, relayed.hopCount)
        assertEquals(7, relayed.ttl)
        assertEquals("relay-R", relayed.deviceId)
        assertEquals(listOf("gateway-B", "relay-R"), relayed.routePath)
        assertEquals("sos-123", relayed.ackForMessageId)
        assertEquals("origin-A", relayed.targetDeviceId)
        assertTrue(relayed.canForward())
    }

    @Test
    fun backendResponseSuccessFlagDistinguishesFailure() {
        val okJson = """{"success": true, "ack_id": null, "message": "SOS stored successfully"}"""
        val failJson = """{"success": false, "ack_id": null, "message": "SOS storage failed"}"""

        assertTrue(sosResponseAdapter.fromJson(okJson)!!.success)
        assertFalse(sosResponseAdapter.fromJson(failJson)!!.success)
    }
}
