package com.resqnet.utils

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.resqnet.R
import com.resqnet.models.MeshPacket
import com.resqnet.services.MeshCommunicationService
import com.resqnet.services.VoiceMonitoringService
import com.resqnet.ui.main.MainActivity
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object NotificationHelper {

    const val CHANNEL_INCOMING_SOS_ID = "resqnet_incoming_sos_alerts"

    // Thread-safe deduplication set to ensure each SOS message_id is notified at most once
    private val notifiedMessageIds: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap())

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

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

            val incomingSosChannel = NotificationChannel(
                CHANNEL_INCOMING_SOS_ID,
                "Incoming SOS Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High priority emergency alerts received via mesh network"
                enableLights(true)
                lightColor = Color.RED
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(incomingSosChannel)
        }
    }

    /**
     * Displays a real local Android notification when a valid new SOS packet
     * is received on this device via the mesh network.
     */
    fun showIncomingSOSNotification(context: Context, packet: MeshPacket) {
        // 1. Deduplication check: prevent multiple popups for the same message_id
        if (!notifiedMessageIds.add(packet.messageId)) {
            Log.d(
                "ResQNet-MeshSOS",
                "NOTIFICATION_DUPLICATE_SKIPPED: message_id=${packet.messageId}"
            )
            return
        }

        // 2. Runtime permission verification (Android 13+ POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permStatus = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            )
            if (permStatus != PackageManager.PERMISSION_GRANTED) {
                Log.w(
                    "ResQNet-MeshSOS",
                    "NOTIFICATION_PERMISSION_DENIED: POST_NOTIFICATIONS not granted for message_id=${packet.messageId}"
                )
                return
            }
        }

        // 3. System-level notification enabled check
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) {
            Log.w(
                "ResQNet-MeshSOS",
                "NOTIFICATION_PERMISSION_DENIED: App notifications disabled in system settings for message_id=${packet.messageId}"
            )
            return
        }

        // Ensure notification channels exist (idempotent)
        createChannels(context)

        Log.i(
            "ResQNet-MeshSOS",
            "NOTIFICATION_REQUESTED: message_id=${packet.messageId}, origin=${packet.originDeviceId}, hop=${packet.hopCount}"
        )

        try {
            val originLabel = when {
                packet.originDeviceId.isNotEmpty() -> packet.originDeviceId
                packet.deviceId.isNotEmpty() -> packet.deviceId
                else -> "Nearby Device"
            }

            val summaryText = "SOS received from $originLabel • Hop: ${packet.hopCount}"

            val detailText = buildString {
                append("Emergency SOS alert from $originLabel\n")
                append("Disaster: ${packet.disasterType}")
                if (packet.voiceDetected) {
                    append(" • Voice Distress: Yes")
                }
                append(" • Hop: ${packet.hopCount}")
                if (packet.latitude != 0.0 || packet.longitude != 0.0) {
                    append(
                        String.format(
                            Locale.US,
                            "\nCoordinates: %.5f, %.5f",
                            packet.latitude,
                            packet.longitude
                        )
                    )
                }
            }

            val tapIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("extra_navigate_to", "sos")
                putExtra("extra_sos_id", packet.messageId)
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                packet.messageId.hashCode(),
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_SOS_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("🚨 Incoming SOS Alert")
                .setContentText(summaryText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detailText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .build()

            val notificationId = (packet.messageId.hashCode() and 0x7FFFFFFF)
            notificationManager.notify(notificationId, notification)

            Log.i(
                "ResQNet-MeshSOS",
                "NOTIFICATION_POSTED: message_id=${packet.messageId}, notification_id=$notificationId, hop=${packet.hopCount}"
            )
        } catch (e: SecurityException) {
            Log.w(
                "ResQNet-MeshSOS",
                "NOTIFICATION_PERMISSION_DENIED: SecurityException posting notification for message_id=${packet.messageId}: ${e.message}"
            )
        } catch (e: Exception) {
            Log.e(
                "ResQNet-MeshSOS",
                "NOTIFICATION_ERROR: Error posting notification for message_id=${packet.messageId}: ${e.message}",
                e
            )
        }
    }
}
