package com.resqnet.utils

import android.Manifest
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Runtime permission requests for location, WiFi, Bluetooth, microphone, notifications.
 */
class PermissionHelper(private val activity: ComponentActivity) {

    private val requiredPermissions: Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
        }
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.ACCESS_WIFI_STATE)
        add(Manifest.permission.CHANGE_WIFI_STATE)
    }.toTypedArray()

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onResult?.invoke(results.all { it.value })
    }

    private var onResult: ((Boolean) -> Unit)? = null

    fun requestAll(onComplete: (Boolean) -> Unit) {
        onResult = onComplete
        launcher.launch(requiredPermissions)
    }
}
