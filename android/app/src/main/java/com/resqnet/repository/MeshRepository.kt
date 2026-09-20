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
import com.resqnet.models.PacketType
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
            Log.i("ResQNet-MeshSOS", "MeshRepository: peer connected ($peerHost), immediately flushing DTN queue")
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
                    "ResQNet-MeshSOS",
                    "INCOMING_SOS_DETECTED: Valid new SOS packet from ${packet.originDeviceId.ifEmpty { packet.deviceId }}: id=${packet.messageId}, hop=${packet.hopCount}"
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
                    "Prepared relayed SOS: id=${relayedPacket.messageId}, hop=${relayedPacket.hopCount}, ttl=${relayedPacket.ttl}, route=${relayedPacket.routePath}"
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
                        Log.i("ResQNet-MeshSOS", "Gateway cloud sync SUCCESS for SOS ${relayedPacket.messageId}")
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
            logPacket(
                packet.messageId,
                "SENT",
                "Mesh transmission success",
                packet.hopCount
            )
            Log.i("ResQNet-MeshSOS", "broadcastSOS: packet ${packet.messageId} successfully transmitted via mesh")
        } else {
            Log.d("ResQNet-MeshSOS", "broadcastSOS: packet ${packet.messageId} could not be transmitted (peers empty or failed), remains in DTN queue")
        }

        return sent
    }

    private fun handleWifiConnection(
        info: WifiP2pInfo
    ) {

        if (!info.groupFormed) {
            Log.d("ResQNet-MeshSOS", "handleWifiConnection: groupFormed is false")
            return
        }

        socketManager.startServer()

        if (!info.isGroupOwner) {
            val host =
                info.groupOwnerAddress
                    ?.hostAddress
                    ?: return

            Log.i("ResQNet-MeshSOS", "handleWifiConnection: Client mode, connecting to Group Owner at $host:8988")
            socketManager.connectToHost(host)
        } else {
            Log.i("ResQNet-MeshSOS", "handleWifiConnection: Group Owner mode, ServerSocket listening on 8988, awaiting client connections")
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
