package com.resqnet.networking

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors internet availability of the system default network
 * for hybrid mesh/gateway mode switching.
 */
class ConnectivityMonitor(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _hasInternet = MutableStateFlow(false)
    val hasInternet: StateFlow<Boolean> = _hasInternet.asStateFlow()

    @Volatile
    private var isRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Log.i("ResQNet-MeshSOS", "DEFAULT_NETWORK_AVAILABLE: network=$network")
            updateConnectivity(checkCurrentConnectivity(), "DEFAULT_NETWORK_AVAILABLE")
        }

        override fun onLost(network: Network) {
            Log.i("ResQNet-MeshSOS", "DEFAULT_NETWORK_LOST: network=$network")
            updateConnectivity(checkCurrentConnectivity(), "DEFAULT_NETWORK_LOST")
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            updateConnectivity(validated, "DEFAULT_NETWORK_CAPABILITIES_CHANGED")
        }

        override fun onUnavailable() {
            updateConnectivity(false, "DEFAULT_NETWORK_UNAVAILABLE")
        }
    }

    @Synchronized
    fun start() {
        val initial = checkCurrentConnectivity()
        _hasInternet.value = initial
        Log.i("ResQNet-MeshSOS", "CONNECTIVITY_STATE_CHANGED: initial hasInternet=$initial (source=START)")
        Log.i("ResQNet-MeshSOS", "GATEWAY_STATUS_UPDATED: isGateway=$initial (source=START)")

        if (isRegistered) {
            return
        }

        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            isRegistered = true
        } catch (e: Exception) {
            Log.w("ResQNet-MeshSOS", "Failed to register default network callback: ${e.message}")
        }
    }

    @Synchronized
    fun stop() {
        if (!isRegistered) {
            return
        }
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        } finally {
            isRegistered = false
        }
    }

    private fun updateConnectivity(newState: Boolean, source: String) {
        val previous = _hasInternet.value
        _hasInternet.value = newState
        if (previous != newState) {
            Log.i(
                "ResQNet-MeshSOS",
                "CONNECTIVITY_STATE_CHANGED: hasInternet=$newState (was=$previous, source=$source)"
            )
            Log.i(
                "ResQNet-MeshSOS",
                "GATEWAY_STATUS_UPDATED: isGateway=$newState (source=$source)"
            )
        }
    }

    private fun checkCurrentConnectivity(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
