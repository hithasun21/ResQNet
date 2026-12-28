package com.resqnet.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.resqnet.R
import com.resqnet.ResQNetApplication
import com.resqnet.ui.main.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service for continuous WiFi Direct mesh communication and socket server.
 */
class MeshCommunicationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: ResQNetApplication
    private var recoveryLoopStarted = false

    override fun onCreate() {
        super.onCreate()
        app = ResQNetApplication.get(application)
        Log.i(TAG, "MESH_SERVICE_CREATED: MeshCommunicationService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Mesh network active")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            Log.i(TAG, "MESH_SERVICE_STARTED: foreground service started")
        } catch (e: Exception) {
            Log.e(TAG, "MESH_SERVICE_FOREGROUND_ERROR: failed to start foreground: ${e.message}", e)
        }

        app.meshRepository.socketManager.startServer()
        app.meshRepository.wifiDirectManager.register()
        app.meshRepository.wifiDirectManager.discoverPeers()

        if (!recoveryLoopStarted) {
            recoveryLoopStarted = true
            serviceScope.launch {
                while (isActive) {
                    if (!app.meshRepository.socketManager.hasConnectedPeers()) {
                        Log.i(
                            TAG,
                            "TCP_RECOVERY_ATTEMPT: no connected TCP peers, requesting Wi-Fi Direct connection info"
                        )
                        app.meshRepository.wifiDirectManager.requestConnectionInfo()
                        if (!app.meshRepository.wifiDirectManager.isDiscovering.value) {
                            app.meshRepository.wifiDirectManager.discoverPeers()
                        }
                    }
                    app.meshRepository.dtnQueueManager.processRetryBatch()
                    if (app.connectivityMonitor.hasInternet.value) {
                        try {
                            app.analyticsRepository.uploadUnsyncedAnalytics()
                        } catch (_: Exception) {
                        }
                    }
                    delay(15_000)
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "MESH_SERVICE_DESTROYED: shutting down mesh service")
        serviceScope.cancel()
        app.meshRepository.wifiDirectManager.stopDiscovery()
        app.meshRepository.wifiDirectManager.unregister()
        app.meshRepository.socketManager.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "ResQNet-Mesh"
        const val CHANNEL_ID = "resqnet_mesh"
        const val NOTIFICATION_ID = 1001
    }
}
