package com.resqnet.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.resqnet.R
import com.resqnet.ResQNetApplication
import com.resqnet.ui.main.MainActivity
import kotlinx.coroutines.*

/**
 * Foreground service for continuous WiFi Direct mesh communication and socket server.
 */
class MeshCommunicationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: ResQNetApplication

    override fun onCreate() {
        super.onCreate()
        app = ResQNetApplication.get(application)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Mesh network active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        app.meshRepository.socketManager.startServer()
        app.meshRepository.wifiDirectManager.register()
        app.meshRepository.wifiDirectManager.discoverPeers()

        serviceScope.launch {
            while (isActive) {
                if (!app.meshRepository.socketManager.hasConnectedPeers()) {
                    android.util.Log.i(
                        "ResQNet-MeshSOS",
                        "TCP_RECOVERY_ATTEMPT: no connected TCP peers, requesting Wi-Fi Direct connection info"
                    )
                    app.meshRepository.wifiDirectManager.requestConnectionInfo()
                }
                app.meshRepository.dtnQueueManager.processRetryBatch()
                if (app.connectivityMonitor.hasInternet.value) {
                    try {
                        app.analyticsRepository.uploadUnsyncedAnalytics()
                    } catch (_: Exception) {
                    }
                }
                delay(30_000)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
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
        const val CHANNEL_ID = "resqnet_mesh"
        const val NOTIFICATION_ID = 1001
    }
}
