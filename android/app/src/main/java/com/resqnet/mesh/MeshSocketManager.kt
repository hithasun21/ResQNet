package com.resqnet.mesh

import com.resqnet.models.MeshPacket
import com.resqnet.api.ApiClient
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.util.Log
import kotlinx.coroutines.delay
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * TCP socket layer used by the ResQNet Wi-Fi Direct mesh.
 *
 * Each ResQNet device:
 *
 * - runs a small TCP server
 * - keeps connections to known peers
 * - sends MeshPacket JSON over those connections
 * - receives MeshPacket JSON from other nodes
 *
 * MeshRepository handles duplicate suppression and forwarding after
 * a packet arrives here.
 */
class MeshSocketManager(
    private val onPacketReceived: suspend (MeshPacket, String) -> Unit
) {

    companion object {
        private const val SOCKET_PORT = 8988
    }

    var onPeerConnected: ((String) -> Unit)? = null

    private val moshi: Moshi =
        ApiClient.moshiInstance

    private val packetAdapter =
        moshi.adapter(MeshPacket::class.java)

    private val scope =
        CoroutineScope(
            Dispatchers.IO + Job()
        )

    private val peers =
        ConcurrentHashMap<String, Socket>()

    private val connectingHosts =
        ConcurrentHashMap.newKeySet<String>()

    private var serverSocket: ServerSocket? = null

    private var serverJob: Job? = null

    init {
        startServer()
    }

    /**
     * Starts the TCP server used by this node.
     */
    fun startServer() {

        if (serverJob?.isActive == true && serverSocket != null && !serverSocket!!.isClosed) {
            return
        }

        serverJob =
            scope.launch {

                try {
                    if (serverSocket == null || serverSocket!!.isClosed) {
                        Log.i("ResQNet-MeshSOS", "TCP_SERVER_START: binding to port $SOCKET_PORT")
                        serverSocket = ServerSocket().apply {
                            reuseAddress = true
                            bind(java.net.InetSocketAddress(SOCKET_PORT))
                        }
                    }
                    Log.i("ResQNet-MeshSOS", "TCP_SERVER_LISTENING: listening on port $SOCKET_PORT")

                    while (isActive) {

                        val socket =
                            serverSocket?.accept()
                                ?: break

                        val remoteHost = socket.inetAddress.hostAddress ?: "unknown"
                        Log.i("ResQNet-MeshSOS", "TCP_PEER_ACCEPTED: Accepted incoming peer socket from $remoteHost")
                        handleIncomingConnection(socket)
                    }

                } catch (e: Exception) {
                    Log.d("ResQNet-MeshSOS", "ServerSocket closed: ${e.message}")
                }
            }
    }

    /**
     * Stops the TCP server.
     *
     * This is used by MeshCommunicationService when the service
     * is stopped.
     */
    fun stopServer() {

        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }

        serverSocket = null

        serverJob?.cancel()
        serverJob = null
    }

    /**
     * Handles a newly accepted TCP connection.
     */
    private fun handleIncomingConnection(
        socket: Socket
    ) {

        scope.launch {

            val peerHost =
                socket.inetAddress.hostAddress
                    ?: "unknown"

            if (peerHost == "127.0.0.1" || peerHost == "localhost" || peerHost == "unknown") {
                Log.d("ResQNet-MeshSOS", "handleIncomingConnection: rejected loopback/unknown peer $peerHost")
                try { socket.close() } catch (_: Exception) {}
                return@launch
            }

            peers[peerHost] = socket
            Log.i("ResQNet-MeshSOS", "TCP_PEER_REGISTERED: handleIncomingConnection: peer $peerHost registered. Total peers: ${peers.size}")
            onPeerConnected?.invoke(peerHost)

            try {

                val reader =
                    BufferedReader(
                        InputStreamReader(
                            socket.getInputStream(),
                            Charsets.UTF_8
                        )
                    )

                while (isActive) {

                    val line =
                        reader.readLine()
                            ?: break

                    if (line.isBlank()) {
                        continue
                    }

                    val packet =
                        try {
                            packetAdapter.fromJson(line)
                        } catch (e: Exception) {
                            Log.e("ResQNet-MeshSOS", "Failed to deserialize packet from $peerHost: ${e.message}")
                            null
                        }

                    if (packet != null) {
                        Log.i(
                            "ResQNet-MeshSOS",
                            "INCOMING_PACKET_RECEIVED: from $peerHost: id=${packet.messageId}, type=${packet.packetType}, hop=${packet.hopCount}, origin=${packet.originDeviceId}"
                        )

                        onPacketReceived(
                            packet,
                            peerHost
                        )
                    }
                }

            } catch (e: Exception) {
                Log.d("ResQNet-MeshSOS", "Connection closed for $peerHost: ${e.message}")
            } finally {

                peers.remove(peerHost)

                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    /**
     * Registers a peer using its Wi-Fi Direct IP address.
     *
     * The connection is established lazily if it is not already open.
     */
    fun registerPeer(
        peerId: String,
        host: String
    ) {
        connectToHost(host)
    }

    fun hasConnectedPeers(): Boolean =
        peers.any { (host, socket) ->
            host != "127.0.0.1" &&
                host != "localhost" &&
                socket.isConnected &&
                !socket.isClosed
        }

    fun connectToHost(host: String) {
        if (host.isBlank() || host == "127.0.0.1" || host == "localhost") {
            return
        }

        if (!connectingHosts.add(host)) {
            Log.d("ResQNet-MeshSOS", "connectToHost: connection attempt already in progress for $host")
            return
        }

        scope.launch {
            try {
                val existing =
                    peers[host]

                if (
                    existing != null &&
                    existing.isConnected &&
                    !existing.isClosed
                ) {
                    Log.d("ResQNet-MeshSOS", "connectToHost: already connected to $host")
                    return@launch
                }

                // Retry loop with backoff: handles DHCP assignment lag on Wi-Fi Direct
                for (attempt in 1..5) {
                    if (!isActive) break

                    try {
                        Log.d("ResQNet-MeshSOS", "TCP_CLIENT_CONNECT_ATTEMPT: Connecting to Group Owner $host:$SOCKET_PORT (attempt $attempt/5)...")
                        val socket = Socket()
                        socket.tcpNoDelay = true
                        socket.connect(
                            java.net.InetSocketAddress(
                                host,
                                SOCKET_PORT
                            ),
                            3000
                        )

                        peers[host] = socket
                        Log.i("ResQNet-MeshSOS", "TCP_CLIENT_CONNECTED: Successfully connected to Group Owner $host:$SOCKET_PORT")
                        Log.i("ResQNet-MeshSOS", "TCP_PEER_REGISTERED: peer $host registered. Total peers: ${peers.size}")
                        onPeerConnected?.invoke(host)

                        listenToPeer(
                            socket,
                            host
                        )
                        break

                    } catch (e: Exception) {
                        Log.w("ResQNet-MeshSOS", "connectToHost attempt $attempt failed to $host: ${e.message}")
                        peers.remove(host)
                        if (attempt < 5) {
                            delay(1000)
                        }
                    }
                }
            } finally {
                connectingHosts.remove(host)
            }
        }
    }

    /**
     * Continuously listens to an outgoing peer connection.
     */
    private fun listenToPeer(
        socket: Socket,
        peerHost: String
    ) {

        scope.launch {

            try {

                val reader =
                    BufferedReader(
                        InputStreamReader(
                            socket.getInputStream(),
                            Charsets.UTF_8
                        )
                    )

                while (isActive) {

                    val line =
                        reader.readLine()
                            ?: break

                    if (line.isBlank()) {
                        continue
                    }

                    val packet =
                        try {
                            packetAdapter.fromJson(line)
                        } catch (e: Exception) {
                            Log.e("ResQNet-MeshSOS", "Failed to deserialize packet from $peerHost: ${e.message}")
                            null
                        }

                    if (packet != null) {
                        Log.i(
                            "ResQNet-MeshSOS",
                            "INCOMING_PACKET_RECEIVED: from $peerHost: id=${packet.messageId}, type=${packet.packetType}, hop=${packet.hopCount}, origin=${packet.originDeviceId}"
                        )

                        onPacketReceived(
                            packet,
                            peerHost
                        )
                    }
                }

            } catch (e: Exception) {
                Log.d("ResQNet-MeshSOS", "listenToPeer closed for $peerHost: ${e.message}")
            } finally {

                peers.remove(peerHost)

                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    /**
     * Sends a MeshPacket to every currently connected peer.
     *
     * Returns true when at least one peer successfully receives
     * the packet.
     */
    suspend fun broadcastPacket(
        packet: MeshPacket
    ): Boolean {

        // Filter out loopback addresses if any
        val validPeers = peers.filter { (host, _) -> host != "127.0.0.1" && host != "localhost" }

        if (validPeers.isEmpty()) {
            Log.d("ResQNet-MeshSOS", "broadcastPacket: no connected remote peers (total peers in map: ${peers.size})")
            return false
        }

        val json =
            packetAdapter.toJson(packet)

        var sentSuccessfully = false

        val disconnectedPeers =
            mutableListOf<String>()

        for ((host, socket) in validPeers) {

            try {

                if (
                    !socket.isConnected ||
                    socket.isClosed
                ) {
                    disconnectedPeers.add(host)
                    continue
                }

                Log.i(
                    "ResQNet-MeshSOS",
                    "SOS_PACKET_SEND_ATTEMPT: sending id=${packet.messageId} to $host (hop=${packet.hopCount}, ttl=${packet.ttl})"
                )

                val writer =
                    PrintWriter(
                        OutputStreamWriter(
                            socket.getOutputStream(),
                            Charsets.UTF_8
                        ),
                        true
                    )

                writer.println(json)
                writer.flush()

                if (writer.checkError()) {
                    Log.w("ResQNet-MeshSOS", "SOS_PACKET_SEND_FAILED: PrintWriter checkError() reported error writing to $host")
                    disconnectedPeers.add(host)
                } else {
                    Log.i(
                        "ResQNet-MeshSOS",
                        "SOS_PACKET_SEND_SUCCESS: broadcastPacket SUCCESS to $host: id=${packet.messageId}, hop=${packet.hopCount}, ttl=${packet.ttl}, route=${packet.routePath}"
                    )
                    sentSuccessfully = true
                }

            } catch (e: Exception) {
                Log.w("ResQNet-MeshSOS", "SOS_PACKET_SEND_FAILED: broadcastPacket FAILED to $host: ${e.message}")
                disconnectedPeers.add(host)
            }
        }

        disconnectedPeers.forEach { host ->

            peers.remove(host)?.let { socket ->

                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }

        return sentSuccessfully
    }

    /**
     * Closes all mesh connections.
     */
    fun shutdown() {

        stopServer()

        peers.values.forEach { socket ->

            try {
                socket.close()
            } catch (_: Exception) {
            }
        }

        peers.clear()
    }
}