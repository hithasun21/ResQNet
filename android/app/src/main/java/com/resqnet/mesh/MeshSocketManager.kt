package com.resqnet.mesh

import android.util.Log
import com.resqnet.api.ApiClient
import com.resqnet.models.MeshPacket
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * TCP socket layer used by the ResQNet Wi-Fi Direct mesh.
 *
 * Each ResQNet device:
 * - runs a TCP ServerSocket on port 8988
 * - keeps connections to known peers
 * - sends MeshPacket JSON over those connections
 * - receives MeshPacket JSON from other nodes
 */
class MeshSocketManager(
    private val onPacketReceived: suspend (MeshPacket, String) -> Unit
) {

    companion object {
        private const val TAG = "ResQNet-TCP"
        const val SOCKET_PORT = 8988
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val MAX_CONNECT_ATTEMPTS = 5
        private const val CONNECT_RETRY_DELAY_MS = 1_500L
    }

    var onPeerConnected: ((String) -> Unit)? = null

    private val moshi: Moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val peers = ConcurrentHashMap<String, Socket>()
    private val connectingHosts = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var serverJob: Job? = null

    init {
        startServer()
    }

    /**
     * Starts the TCP server used by this node.
     * Synchronized to avoid concurrent bind() races between Application.onCreate()
     * and MeshCommunicationService.onStartCommand().
     */
    @Synchronized
    fun startServer() {
        if (serverJob?.isActive == true && serverSocket != null && !serverSocket!!.isClosed) {
            Log.d(TAG, "TCP_SERVER_ALREADY_RUNNING: ServerSocket already listening on port $SOCKET_PORT")
            return
        }

        // Clean up any stale ServerSocket before starting a new listener
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        serverJob?.cancel()

        serverJob = scope.launch {
            var boundSocket: ServerSocket? = null
            try {
                Log.i(TAG, "TCP_SERVER_START: creating and binding ServerSocket on 0.0.0.0:$SOCKET_PORT")
                boundSocket = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(SOCKET_PORT))
                }
                serverSocket = boundSocket
                Log.i(TAG, "TCP_SERVER_LISTENING: ServerSocket registered and listening on port $SOCKET_PORT")

                while (isActive && !boundSocket.isClosed) {
                    val socket = boundSocket.accept()
                    val remoteHost = socket.inetAddress?.hostAddress ?: "unknown"
                    Log.i(TAG, "TCP_CONNECTION_ACCEPTED: incoming TCP connection from $remoteHost:${socket.port}")
                    handleIncomingConnection(socket)
                }
            } catch (e: Exception) {
                if (isActive) {
                    Log.e(TAG, "TCP_SERVER_ERROR: ServerSocket exception on port $SOCKET_PORT: ${e.javaClass.simpleName}: ${e.message}", e)
                } else {
                    Log.i(TAG, "TCP_SERVER_STOPPED: ServerSocket closed (${e.message})")
                }
            } finally {
                try {
                    boundSocket?.close()
                } catch (_: Exception) {
                }
                if (serverSocket === boundSocket) {
                    serverSocket = null
                }
            }
        }
    }

    /**
     * Stops the TCP server.
     */
    @Synchronized
    fun stopServer() {
        Log.i(TAG, "TCP_SERVER_SHUTDOWN: stopping ServerSocket on port $SOCKET_PORT")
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
    private fun handleIncomingConnection(socket: Socket) {
        scope.launch {
            val peerHost = socket.inetAddress?.hostAddress ?: "unknown"

            if (peerHost == "127.0.0.1" || peerHost == "localhost" || peerHost == "unknown") {
                Log.d(TAG, "TCP_PEER_REJECTED: ignoring loopback/unknown peer $peerHost")
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                return@launch
            }

            try {
                socket.tcpNoDelay = true
            } catch (_: Exception) {
            }

            val previous = peers.put(peerHost, socket)
            if (previous != null && previous !== socket) {
                try {
                    previous.close()
                } catch (_: Exception) {
                }
            }

            Log.i(TAG, "TCP_PEER_REGISTERED: peer=$peerHost (incoming), activePeers=${peers.size}")
            onPeerConnected?.invoke(peerHost)

            try {
                val reader = BufferedReader(
                    InputStreamReader(socket.getInputStream(), Charsets.UTF_8)
                )

                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue

                    val packet = try {
                        packetAdapter.fromJson(line)
                    } catch (e: Exception) {
                        Log.e(TAG, "TCP_DESERIALIZE_ERROR: failed to parse packet from $peerHost: ${e.message}")
                        null
                    }

                    if (packet != null) {
                        Log.i(
                            TAG,
                            "TCP_PACKET_RECEIVED: from=$peerHost:$SOCKET_PORT id=${packet.messageId} type=${packet.packetType} hop=${packet.hopCount} origin=${packet.originDeviceId}"
                        )
                        onPacketReceived(packet, peerHost)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "TCP_CONNECTION_CLOSED: incoming socket $peerHost closed: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                peers.remove(peerHost, socket)
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                Log.i(TAG, "TCP_PEER_REMOVED: peer=$peerHost disconnected, activePeers=${peers.size}")
            }
        }
    }

    /**
     * Registers a peer using its Wi-Fi Direct IP address.
     */
    fun registerPeer(peerId: String, host: String) {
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
            Log.w(TAG, "TCP_CLIENT_SKIPPED: invalid target host '$host'")
            return
        }

        val existingNow = peers[host]
        if (existingNow != null && existingNow.isConnected && !existingNow.isClosed) {
            Log.d(TAG, "TCP_CLIENT_ALREADY_CONNECTED: already connected to $host:$SOCKET_PORT")
            return
        }

        if (!connectingHosts.add(host)) {
            Log.d(TAG, "TCP_CLIENT_IN_PROGRESS: connection attempt already in progress for $host:$SOCKET_PORT")
            return
        }

        scope.launch {
            try {
                val existing = peers[host]
                if (existing != null && existing.isConnected && !existing.isClosed) {
                    return@launch
                }

                // Retry loop with delay to handle Wi-Fi Direct DHCP/ARP lag
                for (attempt in 1..MAX_CONNECT_ATTEMPTS) {
                    if (!isActive) break

                    try {
                        Log.i(
                            TAG,
                            "TCP_CLIENT_CONNECT_ATTEMPT: connecting to Group Owner $host:$SOCKET_PORT (attempt $attempt/$MAX_CONNECT_ATTEMPTS)"
                        )
                        val socket = Socket()
                        socket.tcpNoDelay = true
                        socket.connect(InetSocketAddress(host, SOCKET_PORT), CONNECT_TIMEOUT_MS)

                        peers[host] = socket
                        Log.i(
                            TAG,
                            "TCP_CLIENT_CONNECTED: connected to $host:$SOCKET_PORT (localPort=${socket.localPort}), activePeers=${peers.size}"
                        )
                        onPeerConnected?.invoke(host)

                        listenToPeer(socket, host)
                        break
                    } catch (e: Exception) {
                        Log.w(
                            TAG,
                            "TCP_CLIENT_CONNECT_FAILED: attempt $attempt/$MAX_CONNECT_ATTEMPTS to $host:$SOCKET_PORT failed: ${e.javaClass.simpleName}: ${e.message}"
                        )
                        peers.remove(host)
                        if (attempt < MAX_CONNECT_ATTEMPTS) {
                            delay(CONNECT_RETRY_DELAY_MS)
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
    private fun listenToPeer(socket: Socket, peerHost: String) {
        scope.launch {
            try {
                val reader = BufferedReader(
                    InputStreamReader(socket.getInputStream(), Charsets.UTF_8)
                )

                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue

                    val packet = try {
                        packetAdapter.fromJson(line)
                    } catch (e: Exception) {
                        Log.e(TAG, "TCP_DESERIALIZE_ERROR: failed to parse packet from $peerHost: ${e.message}")
                        null
                    }

                    if (packet != null) {
                        Log.i(
                            TAG,
                            "TCP_PACKET_RECEIVED: from=$peerHost:$SOCKET_PORT id=${packet.messageId} type=${packet.packetType} hop=${packet.hopCount} origin=${packet.originDeviceId}"
                        )
                        onPacketReceived(packet, peerHost)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "TCP_CONNECTION_CLOSED: outgoing socket $peerHost closed: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                peers.remove(peerHost, socket)
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                Log.i(TAG, "TCP_PEER_REMOVED: peer=$peerHost disconnected, activePeers=${peers.size}")
            }
        }
    }

    /**
     * Sends a MeshPacket to every currently connected peer.
     * Synchronizes writes per socket so concurrent sends never interleave JSON lines.
     */
    suspend fun broadcastPacket(packet: MeshPacket): Boolean {
        val validPeers = peers.filter { (host, _) -> host != "127.0.0.1" && host != "localhost" }

        if (validPeers.isEmpty()) {
            Log.w(TAG, "TCP_SEND_SKIPPED: no connected remote peers for id=${packet.messageId} type=${packet.packetType}")
            return false
        }

        val json = packetAdapter.toJson(packet)
        var sentSuccessfully = false
        val disconnectedPeers = mutableListOf<String>()

        for ((host, socket) in validPeers) {
            try {
                if (!socket.isConnected || socket.isClosed) {
                    Log.w(TAG, "TCP_SEND_STALE_SOCKET: socket to $host is closed/disconnected")
                    disconnectedPeers.add(host)
                    continue
                }

                Log.i(
                    TAG,
                    "TCP_SEND_START: sending id=${packet.messageId} type=${packet.packetType} to $host:$SOCKET_PORT (hop=${packet.hopCount}, ttl=${packet.ttl})"
                )

                val writeError = synchronized(socket) {
                    val writer = PrintWriter(
                        OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8),
                        true
                    )
                    writer.println(json)
                    writer.flush()
                    writer.checkError()
                }

                if (writeError) {
                    Log.e(TAG, "TCP_SEND_FAILED: PrintWriter checkError() failed writing id=${packet.messageId} to $host:$SOCKET_PORT")
                    disconnectedPeers.add(host)
                } else {
                    Log.i(
                        TAG,
                        "TCP_SEND_SUCCESS: sent id=${packet.messageId} type=${packet.packetType} to $host:$SOCKET_PORT (hop=${packet.hopCount}, ttl=${packet.ttl})"
                    )
                    sentSuccessfully = true
                }
            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "TCP_SEND_FAILED: exception sending id=${packet.messageId} to $host:$SOCKET_PORT: ${e.javaClass.simpleName}: ${e.message}",
                    e
                )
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
