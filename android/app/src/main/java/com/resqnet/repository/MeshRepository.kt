package com.resqnet.repository

import android.content.Context
import android.net.wifi.p2p.WifiP2pInfo
import com.resqnet.database.ResQNetDatabase
import com.resqnet.database.entities.NodeDeviceEntity
import com.resqnet.database.entities.PacketLogEntity
import com.resqnet.mesh.*
import com.resqnet.mesh.dtn.DtnQueueManager
import com.resqnet.mesh.wifi.WifiDirectManager
import com.resqnet.models.MeshPacket
import com.resqnet.models.NodeInfo
import com.resqnet.models.PacketType
import com.resqnet.networking.ConnectivityMonitor
import com.resqnet.networking.GatewayDetector
import com.resqnet.repository.SOSRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Orchestrates mesh receive, duplicate suppression, multi-hop relay, and analytics.
 */
class MeshRepository(
    context: Context,
    database: ResQNetDatabase,
    private val sosRepository: SOSRepository,
    connectivityMonitor: ConnectivityMonitor,
    val socketManager: MeshSocketManager,
    val dtnQueueManager: DtnQueueManager,
    private val forwardingEngine: MeshForwardingEngine
) {
    private val nodeDao = database.nodeDeviceDao()
    private val packetLogDao = database.packetLogDao()
    private val duplicateManager = DuplicateSuppressionManager(database.processedPacketCacheDao())

    val wifiDirectManager = WifiDirectManager(
        context,
        onConnectionInfo = { info -> handleWifiConnection(info) },
        onPeerDiscovered = { node ->
            CoroutineScope(Dispatchers.IO).launch {
                persistPeer(node)
            }
        }
    )

    private val gatewayDetector = GatewayDetector(connectivityMonitor)

    val connectionState: Flow<com.resqnet.models.ConnectionState> = combine(
        nodeDao.observeCount(),
        dtnQueueManager.observePendingCount(),
        connectivityMonitor.hasInternet,
        wifiDirectManager.isDiscovering
    ) { peerCount, pending, hasInternet, discovering ->
        com.resqnet.models.ConnectionState(
            meshPeerCount = peerCount,
            isMeshActive = discovering || peerCount > 0,
            hasInternet = hasInternet,
            isGatewayNode = gatewayDetector.announceAsGateway(),
            transmissionMode = gatewayDetector.getTransmissionMode(),
            pendingPacketCount = pending
        )
    }

    fun observeNodes() = nodeDao.observeAll()
    fun observePacketLogs() = packetLogDao.observeRecent(100)

    suspend fun handleIncomingPacket(packet: MeshPacket, peerHost: String) {
        if (duplicateManager.isDuplicate(packet)) {
            logPacket(packet.messageId, "DUPLICATE", "Suppressed", packet.hopCount)
            return
        }
        duplicateManager.markProcessed(packet)

        when (packet.packetType) {
            PacketType.SOS_ALERT.name -> {
                logPacket(packet.messageId, "RECEIVED", "From $peerHost", packet.hopCount)
                // If we have internet, sync to cloud as gateway
                if (gatewayDetector.announceAsGateway()) {
                    sosRepository.syncToCloud(packet)
                }
            }
            PacketType.GATEWAY_ANNOUNCEMENT.name -> {
                gatewayDetector.registerMeshGateway(
                    NodeInfo(packet.deviceId, packet.deviceId, isGateway = true)
                )
            }
        }

        // Multi-hop relay
        val relayPacket = forwardingEngine.prepareRelay(packet)
        if (relayPacket != null) {
            socketManager.broadcastPacket(relayPacket)
            logPacket(packet.messageId, "RELAYED", "Hop ${relayPacket.hopCount}", relayPacket.hopCount)
        }
    }

    suspend fun broadcastSOS(packet: MeshPacket): Boolean {
        val sent = socketManager.broadcastPacket(packet)
        if (!sent) dtnQueueManager.enqueue(packet)
        return sent
    }

    private fun handleWifiConnection(info: WifiP2pInfo) {
        if (info.groupFormed) {
            val host = info.groupOwnerAddress?.hostAddress ?: return
            socketManager.registerPeer("group_owner", host)
        }
    }

    private suspend fun persistPeer(node: NodeInfo) {
        nodeDao.upsert(
            NodeDeviceEntity(
                deviceId = node.deviceId,
                deviceName = node.deviceName,
                macAddress = node.macAddress,
                isGateway = node.isGateway,
                signalStrength = node.signalStrength,
                reliabilityScore = node.reliabilityScore,
                lastSeenTimestamp = node.lastSeenTimestamp
            )
        )
        node.macAddress.takeIf { it.isNotEmpty() }?.let {
            // Peers will connect via WiFi Direct IP when available
        }
    }

    private suspend fun logPacket(messageId: String, type: String, reason: String, hop: Int) {
        packetLogDao.insert(
            PacketLogEntity(messageId = messageId, eventType = type, reason = reason, hopCount = hop)
        )
    }
}
