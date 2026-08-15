package com.resqnet.mesh

import com.resqnet.api.ApiClient
import com.resqnet.models.MeshPacket
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * TCP socket layer for WiFi Direct P2P mesh communication.
 * Default port 8988 for ResQNet mesh protocol.
 */
class MeshSocketManager(
    private val onPacketReceived: suspend (MeshPacket, String) -> Unit
) {
    companion object {
        const val MESH_PORT = 8988
        const val SOCKET_TIMEOUT_MS = 10_000
        const val MAX_PACKET_SIZE = 64 * 1024
    }

    private val moshi: Moshi = ApiClient.moshiInstance
    private val packetAdapter = moshi.adapter(MeshPacket::class.java)
    private val connectedPeers = ConcurrentHashMap<String, String>() // deviceId -> hostAddress
    private val serverThread = CopyOnWriteArrayList<Thread>()
    @Volatile
    private var serverSocket: ServerSocket? = null

    fun registerPeer(deviceId: String, hostAddress: String) {
        connectedPeers[deviceId] = hostAddress
    }

    fun unregisterPeer(deviceId: String) {
        connectedPeers.remove(deviceId)
    }

    fun getPeerCount(): Int = connectedPeers.size

    /** Starts TCP server to receive mesh packets from peers. */
    fun startServer() {
        if (serverSocket?.isClosed == false) return
        Thread {
            try {
                serverSocket = ServerSocket(MESH_PORT).apply {
                    soTimeout = 0
                }
                while (serverSocket?.isClosed == false) {
                    val client = serverSocket?.accept() ?: break
                    handleIncomingConnection(client)
                }
            } catch (e: Exception) {
                if (serverSocket?.isClosed == false) {
                    e.printStackTrace()
                }
            }
        }.also {
            it.isDaemon = true
            it.start()
            serverThread.add(it)
        }
    }

    private fun handleIncomingConnection(socket: Socket) {
        Thread {
            try {
                socket.soTimeout = SOCKET_TIMEOUT_MS
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val line = reader.readLine() ?: return@Thread
                if (line.length > MAX_PACKET_SIZE) return@Thread
                val packet = packetAdapter.fromJson(line) ?: return@Thread
                val peerHost = socket.inetAddress?.hostAddress ?: "unknown"
                kotlinx.coroutines.runBlocking {
                    onPacketReceived(packet, peerHost)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                socket.close()
            }
        }.start()
    }

    /** Broadcasts packet to all connected mesh peers (controlled flooding). */
    suspend fun broadcastPacket(packet: MeshPacket): Boolean = withContext(Dispatchers.IO) {
        if (connectedPeers.isEmpty()) return@withContext false
        val json = packetAdapter.toJson(packet) ?: return@withContext false
        var anySuccess = false
        connectedPeers.forEach { (_, host) ->
            if (sendToHost(host, json)) anySuccess = true
        }
        anySuccess
    }

    suspend fun sendToPeer(hostAddress: String, packet: MeshPacket): Boolean =
        withContext(Dispatchers.IO) {
            val json = packetAdapter.toJson(packet) ?: return@withContext false
            sendToHost(hostAddress, json)
        }

    private fun sendToHost(host: String, json: String): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, MESH_PORT), SOCKET_TIMEOUT_MS)
                PrintWriter(socket.getOutputStream(), true).println(json)
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    fun stopServer() {
        try {
            serverSocket?.close()
            serverSocket = null
        } catch (_: Exception) { }
    }
}
