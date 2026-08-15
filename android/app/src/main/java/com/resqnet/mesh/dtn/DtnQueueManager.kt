package com.resqnet.mesh.dtn

import com.resqnet.api.ApiClient
import com.resqnet.database.dao.PendingQueueDao
import com.resqnet.database.entities.PendingQueueEntity
import com.resqnet.mesh.MeshForwardingEngine
import com.resqnet.mesh.MeshSocketManager
import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow

/**
 * Delay Tolerant Networking (DTN) store-and-forward queue manager.
 * Persists unsent packets in Room and retries via WorkManager when peers appear.
 */
class DtnQueueManager(
    private val pendingQueueDao: PendingQueueDao,
    private val forwardingEngine: MeshForwardingEngine,
    private val socketManager: MeshSocketManager
) {
    private val moshi: Moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)

    suspend fun enqueue(packet: MeshPacket) {
        val priority = PacketPriority.fromLevel(packet.priority)
        val now = System.currentTimeMillis()
        pendingQueueDao.enqueue(
            PendingQueueEntity(
                messageId = packet.messageId,
                packetJson = packetAdapter.toJson(packet) ?: return,
                priority = packet.priority,
                expiresAt = now + forwardingEngine.packetExpiryMs(priority),
                nextRetryAt = now
            )
        )
    }

    fun observePendingCount(): Flow<Int> = pendingQueueDao.observePendingCount()

    /**
     * Attempts to transmit ready queue entries over mesh sockets.
     * Called by PacketRetryWorker and mesh service on peer discovery.
     */
    suspend fun processRetryBatch(): Int {
        val now = System.currentTimeMillis()
        pendingQueueDao.purgeExpired(now)
        val ready = pendingQueueDao.getReadyForRetry(now, limit = 20)
        var sent = 0
        for (entry in ready) {
            val packet = packetAdapter.fromJson(entry.packetJson) ?: continue
            val success = socketManager.broadcastPacket(packet)
            val priority = PacketPriority.fromLevel(entry.priority)
            if (success) {
                pendingQueueDao.markDelivered(entry.messageId)
                sent++
            } else {
                val nextRetry = now + forwardingEngine.retryIntervalMs(priority, entry.retryCount + 1)
                val status = if (entry.retryCount + 1 >= entry.maxRetries) "FAILED" else "QUEUED"
                pendingQueueDao.updateRetry(entry.messageId, now, nextRetry, status)
            }
        }
        return sent
    }
}
