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
 *
 * Responsibilities:
 * - Persist unsent packets locally.
 * - Retry packets through Wi-Fi Direct mesh.
 * - When internet becomes available, retry queued packets through FastAPI.
 * - Mark successfully delivered packets so they are not retransmitted.
 */
class DtnQueueManager(
    private val pendingQueueDao: PendingQueueDao,
    private val forwardingEngine: MeshForwardingEngine,
    private val socketManager: MeshSocketManager,
    private val hasInternet: () -> Boolean = { false },
    private val cloudSync: suspend (MeshPacket) -> Boolean = { false }
) {

    private val moshi: Moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)

    /**
     * Adds an SOS packet to the persistent DTN queue.
     */
    suspend fun enqueue(packet: MeshPacket) {

        val priority = PacketPriority.fromLevel(packet.priority)
        val now = System.currentTimeMillis()

        pendingQueueDao.enqueue(
            PendingQueueEntity(
                messageId = packet.messageId,
                packetJson = packetAdapter.toJson(packet),
                priority = packet.priority,
                expiresAt = now + forwardingEngine.packetExpiryMs(priority),
                nextRetryAt = now
            )
        )
    }

    /**
     * Observes the number of pending DTN packets.
     */
    fun observePendingCount(): Flow<Int> =
        pendingQueueDao.observePendingCount()

    /**
     * Processes packets waiting in the DTN queue.
     *
     * Delivery order:
     *
     * 1. If internet is available, try FastAPI first.
     * 2. If cloud delivery fails, try Wi-Fi Direct mesh.
     * 3. If both fail, keep the packet queued for another retry.
     */
    suspend fun processRetryBatch(): Int {

        val now = System.currentTimeMillis()

        // Remove packets whose TTL / expiry has passed.
        pendingQueueDao.purgeExpired(now)

        val ready = pendingQueueDao.getReadyForRetry(
            now,
            limit = 20
        )

        var sent = 0

        for (entry in ready) {

            val packet = try {
                packetAdapter.fromJson(entry.packetJson)
            } catch (_: Exception) {
                null
            }

            if (packet == null) {
                continue
            }

            /*
             * ---------------------------------------------------------
             * 1. INTERNET / CLOUD DELIVERY
             * ---------------------------------------------------------
             *
             * This is the missing part from the previous implementation.
             *
             * When internet returns after an SOS was queued, the queued
             * packet is now sent directly to FastAPI.
             */
            if (hasInternet()) {

                val cloudSuccess = try {
                    cloudSync(packet)
                } catch (_: Exception) {
                    false
                }

                if (cloudSuccess) {

                    pendingQueueDao.markDelivered(
                        entry.messageId
                    )

                    sent++
                    continue
                }
            }

            /*
             * ---------------------------------------------------------
             * 2. WI-FI DIRECT / MESH DELIVERY
             * ---------------------------------------------------------
             *
             * If cloud delivery is unavailable or fails, preserve the
             * original DTN mesh behaviour.
             */
            val meshSuccess = try {
                socketManager.broadcastPacket(packet)
            } catch (_: Exception) {
                false
            }

            if (meshSuccess) {

                pendingQueueDao.markDelivered(
                    entry.messageId
                )

                sent++

            } else {

                /*
                 * -----------------------------------------------------
                 * 3. KEEP PACKET QUEUED
                 * -----------------------------------------------------
                 */

                val priority =
                    PacketPriority.fromLevel(entry.priority)

                val nextRetry =
                    now + forwardingEngine.retryIntervalMs(
                        priority,
                        entry.retryCount + 1
                    )

                val status =
                    if (entry.retryCount + 1 >= entry.maxRetries) {
                        "FAILED"
                    } else {
                        "QUEUED"
                    }

                pendingQueueDao.updateRetry(
                    entry.messageId,
                    now,
                    nextRetry,
                    status
                )
            }
        }

        return sent
    }

    suspend fun markDelivered(messageId: String) {
        pendingQueueDao.markDelivered(messageId)
    }
}
