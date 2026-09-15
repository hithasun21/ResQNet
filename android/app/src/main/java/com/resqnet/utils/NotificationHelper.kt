package com.resqnet.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.resqnet.services.MeshCommunicationService
import com.resqnet.services.VoiceMonitoringService

object NotificationHelper {
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            val meshChannel = NotificationChannel(
                MeshCommunicationService.CHANNEL_ID,
                "ResQNet Mesh",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mesh network communication status"
            }
            manager.createNotificationChannel(meshChannel)

            val voiceChannel = NotificationChannel(
                VoiceMonitoringService.CHANNEL_ID,
                "ResQNet Voice SOS",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Voice emergency monitoring status"
            }
            manager.createNotificationChannel(voiceChannel)
        }
    }
}
