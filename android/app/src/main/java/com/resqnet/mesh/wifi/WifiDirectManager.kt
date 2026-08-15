package com.resqnet.mesh.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Looper
import com.resqnet.models.NodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * WiFi Direct MANET peer discovery and connection management.
 * Discovers nearby nodes for multi-hop mesh networking without internet.
 */
@SuppressLint("MissingPermission")
class WifiDirectManager(
    private val context: Context,
    private val onConnectionInfo: (WifiP2pInfo) -> Unit,
    private val onPeerDiscovered: (NodeInfo) -> Unit
) {
    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? =
        manager?.initialize(context, Looper.getMainLooper(), null)

    private val _discoveredPeers = MutableStateFlow<List<NodeInfo>>(emptyList())
    val discoveredPeers: StateFlow<List<NodeInfo>> = _discoveredPeers.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    _isDiscovering.value = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> requestConnectionInfo()
            }
        }
    }

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    fun register() {
        context.registerReceiver(receiver, intentFilter)
    }

    fun unregister() {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Exception) { }
    }

    fun discoverPeers() {
        channel ?: return
        manager?.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { _isDiscovering.value = true }
            override fun onFailure(reason: Int) { _isDiscovering.value = false }
        })
    }

    fun stopDiscovery() {
        channel ?: return
        manager?.stopPeerDiscovery(channel, null)
        _isDiscovering.value = false
    }

    private fun requestPeers() {
        channel ?: return
        manager?.requestPeers(channel) { peers: WifiP2pDeviceList? ->
            val nodes = peers?.deviceList?.map { device -> deviceToNodeInfo(device) } ?: emptyList()
            _discoveredPeers.value = nodes
            nodes.forEach { onPeerDiscovered(it) }
        }
    }

    fun connectToPeer(device: WifiP2pDevice) {
        channel ?: return
        val config = WifiP2pConfig().apply {
            deviceAddress = device.deviceAddress
        }
        manager?.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { requestConnectionInfo() }
            override fun onFailure(reason: Int) { }
        })
    }

    private fun requestConnectionInfo() {
        channel ?: return
        manager?.requestConnectionInfo(channel) { info ->
            if (info != null) onConnectionInfo(info)
        }
    }

    private fun deviceToNodeInfo(device: WifiP2pDevice): NodeInfo =
        NodeInfo(
            deviceId = device.deviceAddress,
            deviceName = device.deviceName,
            macAddress = device.deviceAddress,
            signalStrength = 0,
            lastSeenTimestamp = System.currentTimeMillis()
        )

    fun createGroup() {
        channel ?: return
        manager?.createGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { }
            override fun onFailure(reason: Int) { }
        })
    }
}
