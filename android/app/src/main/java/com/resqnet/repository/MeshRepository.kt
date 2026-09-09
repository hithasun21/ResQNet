package com.resqnet.repository

import android.content.Context
import android.net.wifi.p2p.WifiP2pInfo
import com.resqnet.data.LocationRepository
import com.resqnet.database.ResQNetDatabase
import com.resqnet.database.entities.NodeDeviceEntity
import com.resqnet.database.entities.PacketLogEntity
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
    database: ResQNetDatabase,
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

                logPacket(
                    packet.messageId,
                    "RECEIVED",
                    "From $peerHost",
                    packet.hopCount
                )

                /**
                 * If this node has internet access,
                 * it acts as a gateway.
                 */
                if (
                    gatewayDetector
                        .announceAsGateway()
                ) {

                    sosRepository
                        .syncToCloud(packet)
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

        /**
         * Prepare the packet for the next hop.
         */
        val relayPacket =
            forwardingEngine
                .prepareRelay(packet)

        if (relayPacket != null) {

            socketManager
                .broadcastPacket(
                    relayPacket
                )

            logPacket(
                packet.messageId,
                "RELAYED",
                "Hop ${relayPacket.hopCount}",
                relayPacket.hopCount
            )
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

        if (!sent) {

            /**
             * It was already inserted into DTN by
             * SOSRepository, so we deliberately do
             * not enqueue it again here.
             */
        }

        return sent
    }

    private fun handleWifiConnection(
        info: WifiP2pInfo
    ) {

        if (!info.groupFormed) {
            return
        }

        val host =
            info.groupOwnerAddress
                ?.hostAddress
                ?: return

        socketManager
            .registerPeer(
                "group_owner",
                host
            )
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
