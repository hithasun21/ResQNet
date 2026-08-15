package com.resqnet.utils

import com.resqnet.models.MeshPacket
import java.security.MessageDigest

/**
 * SHA-256 hashing for duplicate packet suppression in controlled flooding.
 */
object PacketHasher {
    fun hash(packet: MeshPacket): String {
        val content = buildString {
            append(packet.messageId)
            append(packet.originDeviceId.ifEmpty { packet.deviceId })
            append(packet.timestamp)
            append(packet.latitude)
            append(packet.longitude)
            append(packet.packetType)
        }
        return sha256(content)
    }

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
