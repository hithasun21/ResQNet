package com.resqnet.mesh.dtn

import com.resqnet.api.ApiClient
import com.resqnet.database.dao.PendingQueueDao
import com.resqnet.database.entities.PendingQueueEntity
import com.resqnet.mesh.MeshForwardingEngine
import com.resqnet.mesh.MeshSocketManager
import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.resqnet.models.PacketType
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
    private val cloudSync: suspend (MeshPacket) -> Boolean = { false },
    private val onMeshRelayed: suspend (MeshPacket) -> Unit = {},
    private val onCloudDelivered: suspend (MeshPacket) -> Unit = {},
    private val onPacketExpired: suspend (MeshPacket) -> Unit = {}
) {

    private val moshi: Moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)

    /**
     * Adds an SOS packet to the persistent DTN queue.
     */
    suspend fun enqueue(packet: MeshPacket) {

        val priority = PacketPriority.fromLevel(packet.priority)
        val now = System.currentTimeMillis()
        val expiry = now + forwardingEngine.packetExpiryMs(priority)

        android.util.Log.i(
            "ResQNet-DTN",
            "DTN_ENQUEUED: packet=${packet.messageId} type=${packet.packetType} priority=${packet.priority} ttl=${packet.ttl} expiresInMs=${expiry - now}"
        )

        pendingQueueDao.enqueue(
            PendingQueueEntity(
                messageId = packet.messageId,
                packetJson = packetAdapter.toJson(packet),
                priority = packet.priority,
                expiresAt = expiry,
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

        if (ready.isNotEmpty()) {
            android.util.Log.i(
                "ResQNet-DTN",
                "DTN_RETRY_BATCH_START: readyCount=${ready.size}, hasInternet=${hasInternet()}, hasConnectedPeers=${socketManager.hasConnectedPeers()}"
            )
        }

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
            if (packet.packetType == PacketType.SOS_ALERT.name && hasInternet()) {

                val cloudSuccess = try {
                    cloudSync(packet)
                } catch (_: Exception) {
                    false
                }

                if (cloudSuccess) {

                    android.util.Log.i(
                        "ResQNet-DTN",
                        "DTN_DELIVERED: packet=${entry.messageId} delivered via cloud"
                    )

                    pendingQueueDao.markDelivered(
                        entry.messageId
                    )
                    onCloudDelivered(packet)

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

                android.util.Log.i(
                    "ResQNet-DTN",
                    "DTN_DELIVERED: packet=${entry.messageId} transmitted via mesh broadcast"
                )

                pendingQueueDao.markDelivered(
                    entry.messageId
                )
                if (packet.packetType == PacketType.SOS_ALERT.name) {
                    onMeshRelayed(packet)
                }

                sent++

            } else {

                /*
                 * -----------------------------------------------------
                 * 3. KEEP PACKET QUEUED
                 * -----------------------------------------------------
                 */

                val priority =
                    PacketPriority.fromLevel(entry.priority)

                val interval = forwardingEngine.retryIntervalMs(
                    priority,
                    entry.retryCount + 1
                )

                // Cap nextRetry to expiry
                val nextRetry = minOf(now + interval, entry.expiresAt)

                // Do not mark FAILED based solely on maxRetries.
                // Keep as QUEUED as long as the packet has not expired (now < entry.expiresAt),
                // ensuring physical Wi-Fi Direct connection delay does not purge active SOS packets.
                val status =
                    if (now >= entry.expiresAt) {
                        "EXPIRED"
                    } else {
                        "QUEUED"
                    }

                android.util.Log.i(
                    "ResQNet-DTN",
                    "DTN_RETRY_SCHEDULED: packet=${entry.messageId} attempt=#${entry.retryCount + 1} status=$status nextRetryInMs=${nextRetry - now}"
                )

                pendingQueueDao.updateRetry(
                    entry.messageId,
                    now,
                    nextRetry,
                    status
                )
                if (status == "EXPIRED" && packet.packetType == PacketType.SOS_ALERT.name) {
                    onPacketExpired(packet)
                }
            }
        }

        return sent
    }

    suspend fun markDelivered(messageId: String) {
        pendingQueueDao.markDelivered(messageId)
    }
}
