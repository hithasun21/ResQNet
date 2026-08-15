package com.resqnet.models

/** Aggregated network connection state for UI indicators. */
data class ConnectionState(
    val meshPeerCount: Int = 0,
    val isMeshActive: Boolean = false,
    val hasInternet: Boolean = false,
    val isGatewayNode: Boolean = false,
    val transmissionMode: TransmissionMode = TransmissionMode.MESH_ONLY,
    val gpsEnabled: Boolean = false,
    val gpsAccuracy: Float = 0f,
    val pendingPacketCount: Int = 0
)
