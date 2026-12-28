package com.resqnet.repository

import android.content.Context
import android.net.wifi.p2p.WifiP2pInfo
import android.util.Log
import com.resqnet.data.LocationRepository
import com.resqnet.data.mappers.EntityMappers
import com.resqnet.database.ResQNetDatabase
import com.resqnet.database.entities.NodeDeviceEntity
import com.resqnet.database.entities.PacketLogEntity
import com.resqnet.utils.DeviceIdProvider
import com.resqnet.utils.NotificationHelper
import com.resqnet.mesh.DuplicateSuppressionManager
import com.resqnet.mesh.MeshForwardingEngine
import com.resqnet.mesh.MeshSocketManager
import com.resqnet.mesh.dtn.DtnQueueManager
import com.resqnet.mesh.wifi.WifiDirectManager
import com.resqnet.models.ConnectionState
import com.resqnet.models.MeshPacket
import com.resqnet.models.NodeInfo
import com.resqnet.models.PacketPriority
import com.resqnet.models.PacketType
import com.resqnet.utils.PacketHasher
import java.util.UUID
import com.resqnet.networking.ConnectivityMonitor
import com.resqnet.networking.GatewayDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Coordinates:
 *
 * - Wi-Fi Direct discovery
 * - packet reception
 * - duplicate suppression
 * - multi-hop forwarding
 * - DTN fallback
 * - packet analytics
 */
class MeshRepository(
    context: Context,
    private val database: ResQNetDatabase,
    private val sosRepository: SOSRepository,
    connectivityMonitor: ConnectivityMonitor,
    val socketManager: MeshSocketManager,
    val dtnQueueManager: DtnQueueManager,
    private val forwardingEngine: MeshForwardingEngine,
    private val locationRepository: LocationRepository? = null
) {

    private val appContext =
        context.applicationContext

    private val nodeDao =
        database.nodeDeviceDao()

    private val packetLogDao =
        database.packetLogDao()

    private val sosDao =
        database.sosPacketDao()

    private val duplicateManager =
        DuplicateSuppressionManager(
            database.processedPacketCacheDao()
        )

    val wifiDirectManager =
        WifiDirectManager(
            context = appContext,

            onConnectionInfo = { info ->
                handleWifiConnection(info)
            },

            onPeerDiscovered = { node ->

                CoroutineScope(
                    Dispatchers.IO
                ).launch {

                    persistPeer(node)
                }
            }
        )

    private val gatewayDetector =
        GatewayDetector(
            connectivityMonitor
        )

    val connectionState:
            Flow<ConnectionState> = combine(

        nodeDao.observeCount(),

        dtnQueueManager
            .observePendingCount(),

        connectivityMonitor
            .hasInternet,

        wifiDirectManager
            .isDiscovering,

        locationRepository?.isGpsAcquired ?: flowOf(true)

    ) {
            peerCount,
            pending,
            hasInternet,
            discovering,
            gpsActive ->

        ConnectionState(

            meshPeerCount =
                peerCount,

            isMeshActive =
                discovering ||
                        peerCount > 0,

            hasInternet =
                hasInternet,

            isGatewayNode =
                gatewayDetector
                    .announceAsGateway(),

            transmissionMode =
                gatewayDetector
                    .getTransmissionMode(),

            gpsEnabled =
                gpsActive,

            pendingPacketCount =
                pending
        )
    }

    init {
        socketManager.onPeerConnected = { peerHost ->
            Log.i("ResQNet-Mesh", "DTN_FLUSH_TRIGGERED: TCP peer connected ($peerHost), flushing DTN queue")
            CoroutineScope(Dispatchers.IO).launch {
                dtnQueueManager.processRetryBatch()
            }
        }

        /**
         * Start Wi-Fi Direct monitoring.
         *
         * The manager uses the application context,
         * so this receiver remains available while
         * the application process is alive.
         */
        wifiDirectManager.register()

        /**
         * Start looking for nearby ResQNet nodes.
         */
        wifiDirectManager.discoverPeers()
    }

    fun observeNodes() =
        nodeDao.observeAll()

    fun observePacketLogs() =
        packetLogDao.observeRecent(100)

    /**
     * Handles packets received from another mesh node.
     */
    suspend fun handleIncomingPacket(
        packet: MeshPacket,
        peerHost: String
    ) {

        /**
         * Duplicate suppression is critical in a mesh.
         *
         * Without this, A -> B -> C -> A could create
         * an endless packet loop.
         */
        if (duplicateManager.isDuplicate(packet)) {
            Log.d("ResQNet-MeshSOS", "Duplicate packet suppressed: ${packet.messageId} from $peerHost")
            logPacket(
                packet.messageId,
                "DUPLICATE",
                "Suppressed from $peerHost",
                packet.hopCount
            )

            return
        }

        duplicateManager
            .markProcessed(packet)

        when (packet.packetType) {

            PacketType.SOS_ALERT.name -> {
                Log.i(
                    "ResQNet-MeshSOS",
                    "Received SOS_ALERT from $peerHost: id=${packet.messageId}, origin=${packet.originDeviceId}, hop=${packet.hopCount}, ttl=${packet.ttl}"
                )

                logPacket(
                    packet.messageId,
                    "RECEIVED",
                    "From $peerHost (hop ${packet.hopCount})",
                    packet.hopCount
                )

                val localDeviceId = DeviceIdProvider.getDeviceId(appContext)

                // Loop prevention: do not process or relay if we are already in route path
                if (packet.routePath.contains(localDeviceId)) {
                    Log.d("ResQNet-MeshSOS", "Loop detected: $localDeviceId already in routePath ${packet.routePath}")
                    return
                }

                // Check that the packet didn't originate from this device itself
                if (packet.originDeviceId == localDeviceId) {
                    Log.d("ResQNet-MeshSOS", "Self packet ignored: origin is local device $localDeviceId")
                    return
                }

                if (!packet.canForward()) {
                    Log.d("ResQNet-MeshSOS", "Packet cannot be forwarded: ttl=${packet.ttl}, hops=${packet.hopCount}")
                    logPacket(packet.messageId, "DROPPED", "TTL expired or max hops reached", packet.hopCount)
                    return
                }

                Log.i(
                    "ResQNet-SOS",
                    "SOS_PACKET_RECEIVED: from=$peerHost id=${packet.messageId} origin=${packet.originDeviceId.ifEmpty { packet.deviceId }} hop=${packet.hopCount} ttl=${packet.ttl}"
                )

                // Display incoming emergency SOS notification popup on Phone B
                try {
                    NotificationHelper.showIncomingSOSNotification(appContext, packet)
                } catch (e: Exception) {
                    Log.e("ResQNet-MeshSOS", "NOTIFICATION_ERROR: Failed to trigger notification: ${e.message}", e)
                }

                // Increment hopCount, decrement TTL, append routePath
                val relayedPacket = packet.forRelay(localDeviceId)
                Log.i(
                    "ResQNet-MeshSOS",
                    "RELAY_PACKET_CREATED: id=${relayedPacket.messageId}, hop=${relayedPacket.hopCount}, ttl=${relayedPacket.ttl}, route=${relayedPacket.routePath}"
                )

                val isGateway = gatewayDetector.announceAsGateway()

                if (isGateway) {
                    Log.i("ResQNet-MeshSOS", "This device is Gateway (internet available). Forwarding relayed SOS to cloud...")

                    // Persist to local database
                    val entity = EntityMappers.meshPacketToEntity(relayedPacket, "RECEIVED")
                    sosDao.insert(entity)

                    // Sync to cloud
                    val cloudSent = sosRepository.syncToCloud(relayedPacket)
                    if (cloudSent) {
                        sosRepository.updateTransmissionStatus(relayedPacket.messageId, "SENT_CLOUD")
                        logPacket(
                            relayedPacket.messageId,
                            "SENT",
                            "Gateway cloud sync success (hop ${relayedPacket.hopCount})",
                            relayedPacket.hopCount
                        )
                        try {
                            AnalyticsRepository(appContext, database).uploadUnsyncedAnalytics()
                        } catch (_: Exception) {}
                        Log.i("ResQNet-SOS", "GATEWAY_CLOUD_SYNC_SUCCESS: SOS ${relayedPacket.messageId} persisted by FastAPI (hop=${relayedPacket.hopCount})")
                        sendDeliveryAck(relayedPacket)
                    } else {
                        Log.w("ResQNet-MeshSOS", "Gateway cloud sync failed. Enqueuing for DTN retry.")
                        dtnQueueManager.enqueue(relayedPacket)
                    }
                } else {
                    Log.i("ResQNet-MeshSOS", "This device is offline relay. Persisting to DTN queue and broadcasting to mesh...")

                    // Persist locally as PENDING
                    val entity = EntityMappers.meshPacketToEntity(relayedPacket, "PENDING")
                    sosDao.insert(entity)

                    // Enqueue in DTN for later retry when internet becomes available
                    dtnQueueManager.enqueue(relayedPacket)

                    // Forward over mesh to other peers
                    val broadcastSent = socketManager.broadcastPacket(relayedPacket)
                    if (broadcastSent) {
                        logPacket(
                            relayedPacket.messageId,
                            "RELAYED",
                            "Hop ${relayedPacket.hopCount}",
                            relayedPacket.hopCount
                        )
                    }
                }
            }

            PacketType.ACKNOWLEDGEMENT.name -> {
                val ackForId = packet.ackForMessageId
                if (ackForId.isBlank()) {
                    Log.w("ResQNet-MeshSOS", "ACK_INVALID: missing ack_for_message_id in ${packet.messageId}")
                    return
                }

                val localDeviceId = DeviceIdProvider.getDeviceId(appContext)
                val existingSos = sosDao.getById(ackForId)
                val isOriginTarget =
                    packet.targetDeviceId == localDeviceId ||
                        (packet.targetDeviceId.isBlank() && existingSos?.deviceId == localDeviceId)

                if (isOriginTarget) {
                    sosRepository.markAcknowledged(ackForId)
                    dtnQueueManager.markDelivered(ackForId)
                    logPacket(
                        ackForId,
                        "ACKNOWLEDGED",
                        "Cloud delivery confirmed by gateway ${packet.originDeviceId}",
                        packet.hopCount
                    )
                    Log.i(
                        "ResQNet-SOS",
                        "SOS_ACK_RECEIVED: origin confirmed cloud delivery for SOS $ackForId via $peerHost (ackId=${packet.messageId})"
                    )
                    return
                }

                if (packet.routePath.contains(localDeviceId)) {
                    Log.d("ResQNet-MeshSOS", "ACK loop detected: $localDeviceId already in ${packet.routePath}")
                    return
                }

                if (packet.originDeviceId == localDeviceId) {
                    return
                }

                if (!packet.canForward()) {
                    Log.d("ResQNet-MeshSOS", "ACK dropped: TTL=${packet.ttl}, hops=${packet.hopCount}")
                    return
                }

                if (existingSos != null) {
                    sosRepository.markAcknowledged(ackForId)
                    dtnQueueManager.markDelivered(ackForId)
                }

                val relayedAck = packet.forRelay(localDeviceId)
                val relayed = socketManager.broadcastPacket(relayedAck)
                if (relayed) {
                    logPacket(ackForId, "ACK_RELAYED", "Hop ${relayedAck.hopCount}", relayedAck.hopCount)
                } else {
                    Log.i("ResQNet-MeshSOS", "ACK_QUEUED: origin unreachable from relay, enqueueing ACK for $ackForId")
                    dtnQueueManager.enqueue(relayedAck)
                }
            }

            PacketType.GATEWAY_ANNOUNCEMENT.name -> {

                gatewayDetector
                    .registerMeshGateway(
                        NodeInfo(
                            deviceId =
                                packet.deviceId,

                            deviceName =
                                packet.deviceId,

                            isGateway =
                                true
                        )
                    )
            }
        }
    }

    /**
     * Broadcasts an SOS through the local mesh.
     *
     * If there is currently no peer, the packet remains
     * in the DTN queue.
     */
    suspend fun broadcastSOS(
        packet: MeshPacket
    ): Boolean {

        val sent =
            socketManager
                .broadcastPacket(packet)

        if (sent) {
            dtnQueueManager.markDelivered(packet.messageId)
            sosRepository.markSentMeshIfPending(packet.messageId)
            logPacket(
                packet.messageId,
                "SENT",
                "Mesh transmission success",
                packet.hopCount
            )
            Log.i("ResQNet-Mesh", "SOS_MESH_SENT: packet=${packet.messageId} transmitted via TCP mesh")
        } else {
            Log.d("ResQNet-Mesh", "SOS_MESH_DEFERRED: packet=${packet.messageId} not transmitted (no connected peers), remains in DTN queue")
        }

        return sent
    }

    /**
     * Called when a queued SOS is confirmed persisted in FastAPI via DTN retry.
     * Generates a delivery ACK only if the SOS originated on another device.
     */
    suspend fun handleCloudDeliveryConfirmed(packet: MeshPacket) {
        if (packet.packetType != PacketType.SOS_ALERT.name) return
        val localDeviceId = DeviceIdProvider.getDeviceId(appContext)
        val originId = packet.originDeviceId.ifEmpty { packet.routePath.firstOrNull().orEmpty() }
        if (originId.isNotEmpty() && originId != localDeviceId) {
            sendDeliveryAck(packet)
        }
    }

    /**
     * Generates and transmits an end-to-end delivery ACK back toward the originating device.
     * Falls back to DTN queue if the originating device or relay is temporarily unreachable.
     */
    suspend fun sendDeliveryAck(sosPacket: MeshPacket) {
        val localDeviceId = DeviceIdProvider.getDeviceId(appContext)
        val targetOrigin = sosPacket.originDeviceId.ifEmpty {
            sosPacket.routePath.firstOrNull().orEmpty()
        }
        if (targetOrigin.isEmpty() || targetOrigin == localDeviceId) {
            return
        }

        val ackPacket = MeshPacket(
            messageId = UUID.randomUUID().toString(),
            packetType = PacketType.ACKNOWLEDGEMENT.name,
            timestamp = System.currentTimeMillis(),
            deviceId = localDeviceId,
            originDeviceId = localDeviceId,
            hopCount = 0,
            ttl = MeshPacket.DEFAULT_TTL,
            priority = PacketPriority.HIGH.level,
            routePath = listOf(localDeviceId),
            ackForMessageId = sosPacket.messageId,
            targetDeviceId = targetOrigin
        ).let { it.copy(payloadHash = PacketHasher.hash(it)) }

        val sent = socketManager.broadcastPacket(ackPacket)
        if (sent) {
            logPacket(sosPacket.messageId, "ACK_SENT", "ACK sent to mesh for $targetOrigin", 0)
            Log.i("ResQNet-SOS", "ACK_SENT: delivery ACK ${ackPacket.messageId} sent for SOS ${sosPacket.messageId} -> $targetOrigin")
        } else {
            logPacket(sosPacket.messageId, "ACK_QUEUED", "ACK queued in DTN for $targetOrigin", 0)
            Log.i("ResQNet-SOS", "ACK_QUEUED: no peer reachable, enqueueing ACK ${ackPacket.messageId} for SOS ${sosPacket.messageId}")
            dtnQueueManager.enqueue(ackPacket)
        }
    }

    private fun handleWifiConnection(
        info: WifiP2pInfo
    ) {
        if (!info.groupFormed) {
            Log.d("ResQNet-Mesh", "handleWifiConnection: groupFormed=false")
            return
        }

        val goIp = info.groupOwnerAddress?.hostAddress
        Log.i(
            "ResQNet-Mesh",
            "WIFI_P2P_GROUP_READY: isGroupOwner=${info.isGroupOwner}, groupOwnerIp=$goIp"
        )

        socketManager.startServer()

        if (!info.isGroupOwner) {
            if (goIp.isNullOrBlank()) {
                Log.w("ResQNet-Mesh", "WIFI_P2P_CLIENT_NO_GO_IP: groupOwnerAddress is null")
                return
            }

            Log.i("ResQNet-Mesh", "WIFI_P2P_CLIENT_CONNECTING: connecting TCP client to Group Owner $goIp:${MeshSocketManager.SOCKET_PORT}")
            socketManager.connectToHost(goIp)
        } else {
            Log.i("ResQNet-Mesh", "WIFI_P2P_GO_LISTENING: Group Owner ServerSocket listening on port ${MeshSocketManager.SOCKET_PORT}")
        }
    }

    private suspend fun persistPeer(
        node: NodeInfo
    ) {

        nodeDao.upsert(
            NodeDeviceEntity(

                deviceId =
                    node.deviceId,

                deviceName =
                    node.deviceName,

                macAddress =
                    node.macAddress,

                isGateway =
                    node.isGateway,

                signalStrength =
                    node.signalStrength,

                reliabilityScore =
                    node.reliabilityScore,

                lastSeenTimestamp =
                    node.lastSeenTimestamp
            )
        )
    }

    private suspend fun logPacket(
        messageId: String,
        type: String,
        reason: String,
        hop: Int
    ) {

        packetLogDao.insert(
            PacketLogEntity(

                messageId =
                    messageId,

                eventType =
                    type,

                reason =
                    reason,

                hopCount =
                    hop
            )
        )
    }
}
