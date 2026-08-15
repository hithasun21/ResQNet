package com.resqnet.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.resqnet.services.MeshCommunicationService

object NotificationHelper {
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                MeshCommunicationService.CHANNEL_ID,
                "ResQNet Mesh",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mesh network communication status"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
