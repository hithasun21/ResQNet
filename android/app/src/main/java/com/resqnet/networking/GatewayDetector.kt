package com.resqnet.networking

import com.resqnet.models.NodeInfo
import com.resqnet.models.TransmissionMode

/**
 * Detects gateway nodes with internet access and determines hybrid transmission mode.
 */
class GatewayDetector(
    private val connectivityMonitor: ConnectivityMonitor
) {
    private var meshGatewayPeer: NodeInfo? = null

    fun announceAsGateway(): Boolean = connectivityMonitor.hasInternet.value

    fun registerMeshGateway(peer: NodeInfo) {
        if (peer.isGateway) meshGatewayPeer = peer
    }

    fun getTransmissionMode(): TransmissionMode = when {
        connectivityMonitor.hasInternet.value -> TransmissionMode.INTERNET_GATEWAY
        meshGatewayPeer != null -> TransmissionMode.HYBRID
        else -> TransmissionMode.MESH_ONLY
    }

    fun getGatewayPeer(): NodeInfo? = meshGatewayPeer
}
