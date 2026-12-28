package com.resqnet.mesh.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.resqnet.models.NodeInfo
import com.resqnet.utils.DeviceIdProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wi-Fi Direct MANET peer discovery and connection management.
 */
@SuppressLint("MissingPermission")
class WifiDirectManager(
    private val context: Context,
    private val onConnectionInfo: (WifiP2pInfo) -> Unit,
    private val onPeerDiscovered: (NodeInfo) -> Unit
) {

    companion object {
        private const val TAG = "ResQNet-WiFiP2P"
        private const val CONNECTION_INFO_RETRY_INTERVAL_MS = 1_500L
        private const val CONNECTION_INFO_TIMEOUT_MS = 10_000L
    }

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager

    @Volatile
    private var channel: WifiP2pManager.Channel? = initializeChannel()

    private fun initializeChannel(): WifiP2pManager.Channel? {
        return manager?.initialize(context, Looper.getMainLooper()) {
            Log.w(TAG, "WIFI_P2P_CHANNEL_DISCONNECTED: WifiP2pManager channel lost, will reinitialize on next start")
            channel = null
        }
    }

    private val _discoveredPeers = MutableStateFlow<List<NodeInfo>>(emptyList())
    val discoveredPeers: StateFlow<List<NodeInfo>> = _discoveredPeers.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    @Volatile
    private var isRegistered = false

    private var connectionInProgress = false
    private var connectingPeerAddress: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var connectionAttemptStartedAtMs: Long = 0L
    private var connectionInfoRetryRunnable: Runnable? = null

    private val receiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    Log.i(TAG, "WIFI_P2P_STATE_CHANGED: enabled=$enabled (state=$state)")
                    if (enabled) {
                        discoverPeers()
                    } else {
                        _isDiscovering.value = false
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    Log.d(TAG, "WIFI_P2P_PEERS_CHANGED_ACTION: requesting peer list")
                    requestPeers()
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO, NetworkInfo::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    Log.i(
                        TAG,
                        "WIFI_P2P_CONNECTION_CHANGED_ACTION: isConnected=${networkInfo?.isConnected}, requesting connection info"
                    )
                    requestConnectionInfo()
                }

                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    }
                    if (device != null) {
                        Log.d(TAG, "WIFI_P2P_THIS_DEVICE: name=${device.deviceName}, status=${device.status}")
                    }
                }
            }
        }
    }

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    /**
     * Starts Wi-Fi Direct monitoring and peer discovery.
     */
    fun start() {
        if (manager == null) {
            Log.e(TAG, "WIFI_P2P_UNSUPPORTED: WifiP2pManager system service unavailable")
            return
        }

        if (channel == null) {
            channel = initializeChannel()
        }

        if (!hasRequiredPermission()) {
            _isDiscovering.value = false
            val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "NEARBY_WIFI_DEVICES"
            } else {
                "ACCESS_FINE_LOCATION"
            }
            Log.w(TAG, "WIFI_P2P_PERMISSION_MISSING: $needed not granted yet, cannot start Wi-Fi Direct")
            return
        }

        if (!isRegistered) {
            try {
                context.registerReceiver(receiver, intentFilter)
                isRegistered = true
                Log.i(TAG, "WIFI_P2P_RECEIVER_REGISTERED: BroadcastReceiver registered")
            } catch (e: Exception) {
                Log.e(TAG, "WIFI_P2P_REGISTER_ERROR: failed to register BroadcastReceiver: ${e.message}", e)
                return
            }
        }

        discoverPeers()

        Log.i(TAG, "WIFI_P2P_STARTED: requesting initial Wi-Fi Direct connection info")
        requestConnectionInfo()
    }

    /**
     * Stops Wi-Fi Direct discovery and unregisters the receiver.
     */
    fun stop() {
        stopDiscovery()
        cancelConnectionInfoRetries()

        connectionInProgress = false
        connectingPeerAddress = null
        connectionAttemptStartedAtMs = 0L

        if (isRegistered) {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
            isRegistered = false
        }
    }

    fun register() {
        start()
    }

    fun unregister() {
        stop()
    }

    /**
     * Starts Wi-Fi Direct peer discovery.
     */
    fun discoverPeers() {
        if (!hasRequiredPermission()) {
            _isDiscovering.value = false
            Log.w(TAG, "WIFI_P2P_DISCOVERY_SKIPPED: missing required Wi-Fi Direct permission")
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: initializeChannel()?.also { channel = it } ?: return

        try {
            Log.i(TAG, "WIFI_P2P_DISCOVERY_START: calling WifiP2pManager.discoverPeers()")
            wifiManager.discoverPeers(
                wifiChannel,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        _isDiscovering.value = true
                        Log.i(TAG, "WIFI_P2P_DISCOVERY_STARTED: peer discovery active")
                    }

                    override fun onFailure(reason: Int) {
                        _isDiscovering.value = false
                        Log.w(TAG, "WIFI_P2P_DISCOVERY_FAILED: discoverPeers failed with reason=$reason")
                    }
                }
            )
        } catch (e: SecurityException) {
            _isDiscovering.value = false
            Log.e(TAG, "WIFI_P2P_DISCOVERY_SECURITY_ERROR: ${e.message}", e)
        }
    }

    /**
     * Stops Wi-Fi Direct peer discovery.
     */
    fun stopDiscovery() {
        if (!hasRequiredPermission()) {
            _isDiscovering.value = false
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {
            wifiManager.stopPeerDiscovery(wifiChannel, null)
        } catch (_: Exception) {
        }

        _isDiscovering.value = false
    }

    /**
     * Requests the currently discovered Wi-Fi Direct peers.
     */
    private fun requestPeers() {
        if (!hasRequiredPermission()) {
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {
            wifiManager.requestPeers(wifiChannel) { peers: WifiP2pDeviceList? ->
                val devices = peers?.deviceList?.toList() ?: emptyList()
                Log.i(TAG, "WIFI_P2P_PEERS_DISCOVERED: count=${devices.size}")

                devices.forEach { d ->
                    Log.i(
                        TAG,
                        "WIFI_P2P_PEER: name=${d.deviceName}, addr=${d.deviceAddress}, status=${peerStatusLabel(d.status)}"
                    )
                }

                val nodes = devices.map { device -> deviceToNodeInfo(device) }
                _discoveredPeers.value = nodes

                nodes.forEach { node ->
                    onPeerDiscovered(node)
                }

                val connectedPeer = devices.firstOrNull { it.status == WifiP2pDevice.CONNECTED }
                if (connectedPeer != null) {
                    Log.i(
                        TAG,
                        "WIFI_P2P_PEER_CONNECTED: ${connectedPeer.deviceName} (${connectedPeer.deviceAddress}), requesting connection info"
                    )
                    requestConnectionInfo()
                }

                val target = devices.firstOrNull { it.status == WifiP2pDevice.AVAILABLE }
                if (target != null && !connectionInProgress) {
                    Log.i(
                        TAG,
                        "WIFI_P2P_AUTO_CONNECT: initiating connect to available peer ${target.deviceName} (${target.deviceAddress})"
                    )
                    connectToPeer(target)
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "WIFI_P2P_REQUEST_PEERS_ERROR: ${e.message}", e)
        }
    }

    private fun peerStatusLabel(status: Int): String = when (status) {
        WifiP2pDevice.CONNECTED -> "CONNECTED"
        WifiP2pDevice.INVITED -> "INVITED"
        WifiP2pDevice.FAILED -> "FAILED"
        WifiP2pDevice.AVAILABLE -> "AVAILABLE"
        WifiP2pDevice.UNAVAILABLE -> "UNAVAILABLE"
        else -> "UNKNOWN($status)"
    }

    /**
     * Automatically connects to a discovered Wi-Fi Direct peer.
     */
    fun connectToPeer(device: WifiP2pDevice) {
        if (!hasRequiredPermission()) {
            return
        }

        if (connectionInProgress) {
            return
        }

        if (device.status == WifiP2pDevice.CONNECTED) {
            Log.i(TAG, "WIFI_P2P_ALREADY_CONNECTED: ${device.deviceAddress}, requesting connection info")
            requestConnectionInfo()
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        val peerAddress = device.deviceAddress
        if (peerAddress.isBlank()) {
            return
        }

        cancelConnectionInfoRetries()
        connectionInProgress = true
        connectingPeerAddress = peerAddress
        connectionAttemptStartedAtMs = System.currentTimeMillis()

        val myDeviceId = DeviceIdProvider.getDeviceId(context)
        val config = WifiP2pConfig().apply {
            deviceAddress = peerAddress
            // Deterministic intent prevents GO negotiation collision when both phones initiate
            groupOwnerIntent = if (myDeviceId > peerAddress) 15 else 0
        }

        Log.i(TAG, "WIFI_P2P_CONNECT_ATTEMPT: connecting to $peerAddress (intent=${config.groupOwnerIntent})")

        try {
            wifiManager.connect(
                wifiChannel,
                config,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        Log.i(TAG, "WIFI_P2P_CONNECT_ACCEPTED: OS accepted connect to $peerAddress")
                        requestConnectionInfo()
                        scheduleConnectionInfoRetry()
                    }

                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "WIFI_P2P_CONNECT_FAILED: connect failed for $peerAddress, reason=$reason")
                        cancelConnectionInfoRetries()
                        connectionInProgress = false
                        connectingPeerAddress = null
                        connectionAttemptStartedAtMs = 0L
                    }
                }
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "WIFI_P2P_CONNECT_SECURITY_ERROR: ${e.message}", e)
            cancelConnectionInfoRetries()
            connectionInProgress = false
            connectingPeerAddress = null
            connectionAttemptStartedAtMs = 0L
        }
    }

    /**
     * Requests current Wi-Fi Direct connection information.
     */
    fun requestConnectionInfo() {
        if (!hasRequiredPermission()) {
            Log.w(TAG, "WIFI_P2P_CONN_INFO_SKIPPED: missing required Wi-Fi Direct permission")
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: initializeChannel()?.also { channel = it } ?: return

        try {
            wifiManager.requestConnectionInfo(wifiChannel) { info ->
                if (info == null) {
                    Log.w(TAG, "WIFI_P2P_CONNECTION_INFO: null returned by WifiP2pManager")
                    return@requestConnectionInfo
                }

                val goIp = info.groupOwnerAddress?.hostAddress
                Log.i(
                    TAG,
                    "WIFI_P2P_CONNECTION_INFO: groupFormed=${info.groupFormed}, isGroupOwner=${info.isGroupOwner}, groupOwnerAddress=$goIp"
                )

                if (info.groupFormed) {
                    connectionInProgress = false
                    connectingPeerAddress = null
                    connectionAttemptStartedAtMs = 0L

                    if (info.isGroupOwner) {
                        Log.i(TAG, "WIFI_P2P_ROLE_IDENTIFIED: role=GROUP_OWNER, goIp=$goIp")
                    } else {
                        Log.i(TAG, "WIFI_P2P_ROLE_IDENTIFIED: role=CLIENT, goIp=$goIp")
                    }

                    if (!info.isGroupOwner && goIp == null) {
                        Log.w(
                            TAG,
                            "WIFI_P2P_DHCP_WAIT: groupFormed=true but groupOwnerAddress is null, retrying in ${CONNECTION_INFO_RETRY_INTERVAL_MS}ms"
                        )
                        scheduleConnectionInfoRetry()
                    } else {
                        cancelConnectionInfoRetries()
                        onConnectionInfo(info)
                    }
                } else if (connectionInProgress) {
                    val elapsedMs = System.currentTimeMillis() - connectionAttemptStartedAtMs
                    if (elapsedMs >= CONNECTION_INFO_TIMEOUT_MS) {
                        Log.w(
                            TAG,
                            "WIFI_P2P_CONNECT_TIMEOUT: groupFormed=false after ${elapsedMs}ms for $connectingPeerAddress, resetting state"
                        )
                        cancelConnectionInfoRetries()
                        connectionInProgress = false
                        connectingPeerAddress = null
                        connectionAttemptStartedAtMs = 0L
                    } else {
                        Log.d(
                            TAG,
                            "WIFI_P2P_GROUP_PENDING: groupFormed=false while connecting to $connectingPeerAddress (${elapsedMs}ms elapsed)"
                        )
                        scheduleConnectionInfoRetry()
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "WIFI_P2P_CONN_INFO_SECURITY_ERROR: ${e.message}", e)
        }
    }

    private fun scheduleConnectionInfoRetry() {
        if (connectionInfoRetryRunnable != null) {
            return
        }

        if (connectionInProgress) {
            val elapsedMs = System.currentTimeMillis() - connectionAttemptStartedAtMs
            if (elapsedMs >= CONNECTION_INFO_TIMEOUT_MS) {
                Log.w(
                    TAG,
                    "WIFI_P2P_CONNECT_TIMEOUT: group did not form within ${CONNECTION_INFO_TIMEOUT_MS}ms for $connectingPeerAddress"
                )
                connectionInProgress = false
                connectingPeerAddress = null
                connectionAttemptStartedAtMs = 0L
                return
            }
        }

        val runnable = Runnable {
            connectionInfoRetryRunnable = null
            requestConnectionInfo()
        }
        connectionInfoRetryRunnable = runnable
        mainHandler.postDelayed(runnable, CONNECTION_INFO_RETRY_INTERVAL_MS)
    }

    private fun cancelConnectionInfoRetries() {
        connectionInfoRetryRunnable?.let { runnable ->
            mainHandler.removeCallbacks(runnable)
        }
        connectionInfoRetryRunnable = null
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
        if (!hasRequiredPermission()) {
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {
            wifiManager.createGroup(
                wifiChannel,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        Log.i(TAG, "WIFI_P2P_GROUP_CREATED: local device created Wi-Fi Direct group")
                        connectionInProgress = false
                    }

                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "WIFI_P2P_GROUP_CREATE_FAILED: reason=$reason")
                        connectionInProgress = false
                    }
                }
            )
        } catch (_: SecurityException) {
        }
    }

    private fun hasRequiredPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        }

        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
}
