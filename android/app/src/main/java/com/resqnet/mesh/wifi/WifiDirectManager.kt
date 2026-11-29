package com.resqnet.mesh.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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
 *
 * Responsibilities:
 *
 * - register the Wi-Fi Direct broadcast receiver
 * - discover nearby ResQNet devices
 * - automatically connect to a discovered ResQNet peer
 * - report Wi-Fi Direct connection information
 * - expose discovered peers to the rest of the application
 */
@SuppressLint("MissingPermission")
class WifiDirectManager(
    private val context: Context,
    private val onConnectionInfo: (WifiP2pInfo) -> Unit,
    private val onPeerDiscovered: (NodeInfo) -> Unit
) {

    companion object {
        private const val AUTO_CONNECT_DELAY_MS = 1_000L
        private const val CONNECTION_INFO_RETRY_INTERVAL_MS = 1_500L
        private const val CONNECTION_INFO_TIMEOUT_MS = 10_000L
    }

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE)
                as? WifiP2pManager

    private val channel: WifiP2pManager.Channel? =
        manager?.initialize(
            context,
            Looper.getMainLooper(),
            null
        )

    private val _discoveredPeers =
        MutableStateFlow<List<NodeInfo>>(emptyList())

    val discoveredPeers: StateFlow<List<NodeInfo>> =
        _discoveredPeers.asStateFlow()

    private val _isDiscovering =
        MutableStateFlow(false)

    val isDiscovering: StateFlow<Boolean> =
        _isDiscovering.asStateFlow()

    private var isRegistered = false

    /**
     * Prevents repeatedly calling connect() while Android
     * is already attempting to form a Wi-Fi Direct group.
     */
    private var connectionInProgress = false

    /**
     * Device address of the peer currently being connected to.
     */
    private var connectingPeerAddress: String? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var connectionAttemptStartedAtMs: Long = 0L
    private var connectionInfoRetryRunnable: Runnable? = null

    private val receiver =
        object : BroadcastReceiver() {

            override fun onReceive(
                ctx: Context?,
                intent: Intent?
            ) {

                when (intent?.action) {

                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {

                        val state =
                            intent.getIntExtra(
                                WifiP2pManager.EXTRA_WIFI_STATE,
                                -1
                            )

                        if (
                            state ==
                            WifiP2pManager.WIFI_P2P_STATE_ENABLED
                        ) {
                            discoverPeers()
                        } else {
                            _isDiscovering.value = false
                        }
                    }

                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        requestPeers()
                    }

                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        Log.i("ResQNet-MeshSOS", "WIFI_P2P_CONNECTION_CHANGED_ACTION: requesting connection info")
                        requestConnectionInfo()
                    }

                    WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                        // Device information changed.
                    }
                }
            }
        }

    private val intentFilter =
        IntentFilter().apply {

            addAction(
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION
            )

            addAction(
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION
            )

            addAction(
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION
            )

            addAction(
                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION
            )
        }

    /**
     * Starts Wi-Fi Direct monitoring and peer discovery.
     */
    fun start() {

        if (!hasRequiredPermission()) {
            _isDiscovering.value = false
            return
        }

        if (!isRegistered) {

            try {

                context.registerReceiver(
                    receiver,
                    intentFilter
                )

                isRegistered = true

            } catch (_: Exception) {
                return
            }
        }

        discoverPeers()

        Log.i("ResQNet-MeshSOS", "WifiDirectManager.start: requesting current Wi-Fi Direct connection info")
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

    /**
     * Kept for compatibility with existing code.
     */
    fun register() {
        start()
    }

    /**
     * Kept for compatibility with existing code.
     */
    fun unregister() {
        stop()
    }

    /**
     * Starts Wi-Fi Direct peer discovery.
     */
    fun discoverPeers() {

        if (!hasRequiredPermission()) {
            _isDiscovering.value = false
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {

            wifiManager.discoverPeers(
                wifiChannel,
                object : WifiP2pManager.ActionListener {

                    override fun onSuccess() {
                        _isDiscovering.value = true
                    }

                    override fun onFailure(reason: Int) {
                        _isDiscovering.value = false
                    }
                }
            )

        } catch (_: SecurityException) {
            _isDiscovering.value = false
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

            wifiManager.stopPeerDiscovery(
                wifiChannel,
                null
            )

        } catch (_: Exception) {
        }

        _isDiscovering.value = false
    }

    /**
     * Requests the currently discovered Wi-Fi Direct peers.
     *
     * For ResQNet we automatically attempt to connect to the
     * first available peer.
     */
    private fun requestPeers() {

        if (!hasRequiredPermission()) {
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {

            wifiManager.requestPeers(
                wifiChannel
            ) { peers: WifiP2pDeviceList? ->

                val devices =
                    peers
                        ?.deviceList
                        ?.toList()
                        ?: emptyList()

                val nodes =
                    devices.map { device ->
                        deviceToNodeInfo(device)
                    }

                _discoveredPeers.value = nodes

                nodes.forEach { node ->
                    onPeerDiscovered(node)
                }

                /**
                 * If an already CONNECTED peer is observed, ensure the current connection info
                 * is requested rather than attempting to reconnect the peer.
                 */
                val connectedPeer =
                    devices.firstOrNull { device ->
                        device.status == WifiP2pDevice.CONNECTED
                    }

                if (connectedPeer != null) {
                    Log.i(
                        "ResQNet-MeshSOS",
                        "requestPeers: found already CONNECTED peer ${connectedPeer.deviceName} (${connectedPeer.deviceAddress}), requesting connection info"
                    )
                    requestConnectionInfo()
                }

                /**
                 * Automatically connect to a discovered peer.
                 *
                 * Connect ONLY to peers in AVAILABLE state to avoid interrupting
                 * INVITED or already CONNECTED peers.
                 */
                val target =
                    devices.firstOrNull { device ->
                        device.status == WifiP2pDevice.AVAILABLE
                    }

                if (target != null && !connectionInProgress) {
                    Log.i("ResQNet-MeshSOS", "requestPeers: found available peer ${target.deviceName} (${target.deviceAddress}), initiating connect")
                    connectToPeer(target)
                }
            }

        } catch (_: SecurityException) {
        }
    }

    /**
     * Automatically connects to a discovered Wi-Fi Direct peer.
     */
    fun connectToPeer(
        device: WifiP2pDevice
    ) {

        if (!hasRequiredPermission()) {
            return
        }

        if (connectionInProgress) {
            return
        }

        if (
            device.status ==
            WifiP2pDevice.CONNECTED
        ) {
            Log.i("ResQNet-MeshSOS", "connectToPeer: peer ${device.deviceAddress} is already CONNECTED, requesting connection info")
            requestConnectionInfo()
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        val peerAddress =
            device.deviceAddress

        if (peerAddress.isBlank()) {
            return
        }

        cancelConnectionInfoRetries()
        connectionInProgress = true
        connectingPeerAddress = peerAddress
        connectionAttemptStartedAtMs = System.currentTimeMillis()

        val myDeviceId = DeviceIdProvider.getDeviceId(context)
        val config =
            WifiP2pConfig().apply {
                deviceAddress = peerAddress
                // Deterministic intent prevents GO negotiation collision when both phones initiate
                groupOwnerIntent = if (myDeviceId > peerAddress) 15 else 0
            }

        Log.i("ResQNet-MeshSOS", "connectToPeer: connecting to $peerAddress (intent=${config.groupOwnerIntent})")

        try {

            wifiManager.connect(
                wifiChannel,
                config,
                object : WifiP2pManager.ActionListener {

                    override fun onSuccess() {
                        Log.i("ResQNet-MeshSOS", "connectToPeer: OS accepted connect to $peerAddress")
                        requestConnectionInfo()
                        scheduleConnectionInfoRetry()
                    }

                    override fun onFailure(reason: Int) {
                        Log.w("ResQNet-MeshSOS", "connectToPeer: connect failed for $peerAddress, reason=$reason")
                        cancelConnectionInfoRetries()
                        connectionInProgress = false
                        connectingPeerAddress = null
                        connectionAttemptStartedAtMs = 0L
                    }
                }
            )

        } catch (_: SecurityException) {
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
            return
        }

        val wifiManager = manager ?: return
        val wifiChannel = channel ?: return

        try {

            wifiManager.requestConnectionInfo(
                wifiChannel
            ) { info ->

                if (info != null) {
                    Log.i(
                        "ResQNet-MeshSOS",
                        "requestConnectionInfo: groupFormed=${info.groupFormed}, isGroupOwner=${info.isGroupOwner}, groupOwnerAddress=${info.groupOwnerAddress?.hostAddress}"
                    )

                    if (info.groupFormed) {

                        connectionInProgress = false
                        connectingPeerAddress = null
                        connectionAttemptStartedAtMs = 0L

                        if (!info.isGroupOwner && info.groupOwnerAddress == null) {
                            Log.w(
                                "ResQNet-MeshSOS",
                                "CONNECTION_INFO_RETRY_SCHEDULED: groupFormed=true but groupOwnerAddress is null (DHCP lag), retrying in ${CONNECTION_INFO_RETRY_INTERVAL_MS}ms"
                            )
                            scheduleConnectionInfoRetry()
                        } else {
                            cancelConnectionInfoRetries()
                            /**
                             * The Wi-Fi Direct group has actually formed.
                             *
                             * MeshRepository will now determine the
                             * correct TCP peer address.
                             */
                            onConnectionInfo(info)
                        }
                    } else if (connectionInProgress) {
                        val elapsedMs = System.currentTimeMillis() - connectionAttemptStartedAtMs
                        if (elapsedMs >= CONNECTION_INFO_TIMEOUT_MS) {
                            Log.w(
                                "ResQNet-MeshSOS",
                                "CONNECTION_INFO_RETRY_TIMEOUT: groupFormed=false after ${elapsedMs}ms for $connectingPeerAddress, resetting connectionInProgress"
                            )
                            cancelConnectionInfoRetries()
                            connectionInProgress = false
                            connectingPeerAddress = null
                            connectionAttemptStartedAtMs = 0L
                        } else {
                            Log.d(
                                "ResQNet-MeshSOS",
                                "CONNECTION_INFO_RETRY_SCHEDULED: groupFormed=false while connecting to $connectingPeerAddress (${elapsedMs}ms elapsed), retrying in ${CONNECTION_INFO_RETRY_INTERVAL_MS}ms"
                            )
                            scheduleConnectionInfoRetry()
                        }
                    }
                }
            }

        } catch (_: SecurityException) {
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
                    "ResQNet-MeshSOS",
                    "CONNECTION_INFO_RETRY_TIMEOUT: group did not form within ${CONNECTION_INFO_TIMEOUT_MS}ms for $connectingPeerAddress"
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

    /**
     * Converts an Android Wi-Fi Direct device into our
     * application-level NodeInfo model.
     */
    private fun deviceToNodeInfo(
        device: WifiP2pDevice
    ): NodeInfo =
        NodeInfo(
            deviceId =
                device.deviceAddress,

            deviceName =
                device.deviceName,

            macAddress =
                device.deviceAddress,

            signalStrength =
                0,

            lastSeenTimestamp =
                System.currentTimeMillis()
        )

    /**
     * Creates a Wi-Fi Direct group manually if required.
     */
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
                        connectionInProgress = false
                    }

                    override fun onFailure(reason: Int) {
                        connectionInProgress = false
                    }
                }
            )

        } catch (_: SecurityException) {
        }
    }

    /**
     * Checks the Android version-specific Wi-Fi Direct permission.
     */
    private fun hasRequiredPermission(): Boolean {

        if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {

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