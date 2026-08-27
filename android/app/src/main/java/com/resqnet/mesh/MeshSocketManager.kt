package com.resqnet.mesh

import com.resqnet.models.MeshPacket
import com.resqnet.api.ApiClient
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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

    private var serverSocket: ServerSocket? = null

    private var serverJob: Job? = null

    init {
        startServer()
    }

    /**
     * Starts the TCP server used by this node.
     */
    fun startServer() {

        if (serverJob?.isActive == true) {
            return
        }

        serverJob =
            scope.launch {

                try {

                    serverSocket =
                        ServerSocket(SOCKET_PORT)

                    while (isActive) {

                        val socket =
                            serverSocket?.accept()
                                ?: break

                        handleIncomingConnection(socket)
                    }

                } catch (_: Exception) {
                    // Server stops when the application is shutting down.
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

            peers[peerHost] = socket

            try {

                val reader =
                    BufferedReader(
                        InputStreamReader(
                            socket.getInputStream()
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
                        } catch (_: Exception) {
                            null
                        }

                    if (packet != null) {

                        onPacketReceived(
                            packet,
                            peerHost
                        )
                    }
                }

            } catch (_: Exception) {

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

        if (host.isBlank()) {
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
                    return@launch
                }

                val socket =
                    Socket()

                socket.connect(
                    java.net.InetSocketAddress(
                        host,
                        SOCKET_PORT
                    ),
                    5000
                )

                peers[host] = socket

                listenToPeer(
                    socket,
                    host
                )

            } catch (_: Exception) {

                peers.remove(host)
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
                            socket.getInputStream()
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
                        } catch (_: Exception) {
                            null
                        }

                    if (packet != null) {

                        onPacketReceived(
                            packet,
                            peerHost
                        )
                    }
                }

            } catch (_: Exception) {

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

        if (peers.isEmpty()) {
            return false
        }

        val json =
            packetAdapter.toJson(packet)

        var sentSuccessfully = false

        val disconnectedPeers =
            mutableListOf<String>()

        for ((host, socket) in peers) {

            try {

                if (
                    !socket.isConnected ||
                    socket.isClosed
                ) {
                    disconnectedPeers.add(host)
                    continue
                }

                val writer =
                    PrintWriter(
                        OutputStreamWriter(
                            socket.getOutputStream()
                        ),
                        true
                    )

                writer.println(json)
                writer.flush()

                sentSuccessfully = true

            } catch (_: Exception) {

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