package com.resqnet.mesh

import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.resqnet.utils.DeviceIdProvider
import android.content.Context

/**
 * Controlled flooding multi-hop forwarding engine.
 * Implements TTL decrement, hop count increment, and priority-based relay ordering.
 */
class MeshForwardingEngine(private val context: Context) {

    private val localDeviceId: String by lazy { DeviceIdProvider.getDeviceId(context) }

    /**
     * Determines if this node should relay the packet to peers.
     * Returns relay-ready packet or null if forwarding should stop.
     */
    fun prepareRelay(packet: MeshPacket): MeshPacket? {
        if (!packet.canForward()) return null
        // Do not relay if we are already in the route path (loop prevention)
        if (packet.routePath.contains(localDeviceId)) return null
        return packet.forRelay(localDeviceId)
    }

    /**
     * Sorts packets for transmission: HIGH priority first, then by timestamp (FIFO).
     */
    fun prioritizeForForwarding(packets: List<MeshPacket>): List<MeshPacket> =
        packets.sortedWith(
            compareByDescending<MeshPacket> { it.priorityEnum().level }
                .thenBy { it.timestamp }
        )

    /** Retry interval in ms based on priority (critical packets retry faster). */
    fun retryIntervalMs(priority: PacketPriority, retryCount: Int): Long {
        val base = when (priority) {
            PacketPriority.HIGH -> 5_000L
            PacketPriority.MEDIUM -> 15_000L
            PacketPriority.LOW -> 60_000L
        }
        return base * (1 shl retryCount.coerceAtMost(5)) // exponential backoff cap
    }

    fun packetExpiryMs(priority: PacketPriority): Long {
        val hours = when (priority) {
            PacketPriority.HIGH -> 72L
            PacketPriority.MEDIUM -> 48L
            PacketPriority.LOW -> 24L
        }
        return hours * 3600_000L
    }
}
