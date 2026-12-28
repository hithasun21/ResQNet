package com.resqnet.repository

import android.content.Context
import com.resqnet.api.ApiClient
import com.resqnet.api.dto.LocationDto
import com.resqnet.api.dto.SendSOSRequest
import com.resqnet.data.DisasterContextService
import com.resqnet.data.DisasterContextServiceImpl
import com.resqnet.data.LocationRepository
import com.resqnet.data.mappers.EntityMappers
import com.resqnet.database.ResQNetDatabase
import com.resqnet.database.entities.PacketLogEntity
import com.resqnet.mesh.dtn.DtnQueueManager
import com.resqnet.models.MeshPacket
import com.resqnet.models.PacketPriority
import com.resqnet.models.PacketType
import com.resqnet.utils.BatterySignalProvider
import com.resqnet.utils.DeviceIdProvider
import com.resqnet.utils.PacketHasher
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Repository for SOS alert lifecycle:
 * create, store, mesh transmit and cloud sync.
 */
class SOSRepository(
    private val context: Context,
    private val database: ResQNetDatabase,
    private val dtnQueueManager: DtnQueueManager,
    private val locationRepository: LocationRepository,
    private val disasterContextService: DisasterContextService = DisasterContextServiceImpl()
) {

    private val sosDao = database.sosPacketDao()
    private val packetLogDao = database.packetLogDao()
    private val deviceId = DeviceIdProvider.getDeviceId(context)

    fun observeSOSHistory(): Flow<List<com.resqnet.database.entities.SOSPacketEntity>> =
        sosDao.observeAll()

    fun observeSOSById(messageId: String): Flow<com.resqnet.database.entities.SOSPacketEntity?> =
        sosDao.observeById(messageId)

    suspend fun markSentMeshIfPending(messageId: String) {
        android.util.Log.i("ResQNet-SOS", "SOS_STATUS_UPDATED: messageId=$messageId status=SENT_MESH")
        sosDao.markSentMeshIfPending(messageId)
    }

    suspend fun markAcknowledged(messageId: String) {
        android.util.Log.i("ResQNet-SOS", "SOS_STATUS_UPDATED: messageId=$messageId status=ACKNOWLEDGED")
        sosDao.markAcknowledged(messageId)
    }

    suspend fun markFailedIfUnacknowledged(messageId: String) {
        android.util.Log.w("ResQNet-SOS", "SOS_STATUS_UPDATED: messageId=$messageId status=FAILED")
        sosDao.markFailedIfUnacknowledged(messageId)
    }

    /**
     * Creates and persists an SOS packet, then enqueues it
     * for DTN / mesh transmission.
     */
    suspend fun triggerSOS(
        priority: PacketPriority = PacketPriority.HIGH,
        voiceDetected: Boolean = false,
        silentMode: Boolean = false,
        disasterType: String = "SOS"
    ): Result<MeshPacket> {

        // DATA HONESTY (Phase 5 Step 1): real GPS is required for
        // location-bearing SOS. Never substitute fallback coordinates.
        // Null means no valid device fix — fail cleanly so the UI reports
        // failure instead of sending fabricated coordinates to POST /sos.
        val location = locationRepository.getLastLocation()
            ?: return Result.failure(Exception("Valid GPS location unavailable — enable location and retry. SOS not sent."))

        val contextResult = disasterContextService.fetchContext(
            location.latitude,
            location.longitude,
            deviceId
        )

        val riskScore = contextResult.getOrNull()?.riskScore ?: 0.5f

        val packet = MeshPacket(
            messageId = UUID.randomUUID().toString(),
            packetType = PacketType.SOS_ALERT.name,
            timestamp = System.currentTimeMillis(),
            latitude = location.latitude,
            longitude = location.longitude,
            deviceId = deviceId,
            originDeviceId = deviceId,
            hopCount = 0,
            ttl = com.resqnet.BuildConfig.DEFAULT_TTL,
            priority = priority.level,
            batteryLevel = BatterySignalProvider.getBatteryLevel(context),
            signalStrength = BatterySignalProvider.getWifiSignalStrength(context),
            voiceDetected = voiceDetected,
            disasterRiskScore = riskScore,
            payloadHash = "",
            silentMode = silentMode,
            accuracyMeters = location.accuracyMeters,
            routePath = listOf(deviceId),
            disasterType = disasterType
        ).let {
            it.copy(payloadHash = PacketHasher.hash(it))
        }

        val entity = EntityMappers.meshPacketToEntity(packet, "PENDING")

        sosDao.insert(entity)
        dtnQueueManager.enqueue(packet)

        logEvent(
            packet.messageId,
            "CREATED",
            "SOS triggered",
            packet.hopCount
        )

        return Result.success(packet)
    }

    suspend fun updateTransmissionStatus(
        messageId: String,
        status: String
    ) {
        sosDao.updateStatus(messageId, status)
    }

    /**
     * Sends ONLY the required SOS information to FastAPI.
     *
     * Payload:
     * message_id
     * disaster_type
     * priority
     * timestamp
     * voice_detected
     * ttl
     * hop_count
     * location
     */
    suspend fun syncToCloud(packet: MeshPacket): Boolean {

        val request = SendSOSRequest(
            messageId = packet.messageId,

            disasterType = packet.disasterType,

            priority = packet.priority,

            timestamp = packet.timestamp,

            voiceDetected = packet.voiceDetected,

            ttl = packet.ttl,

            hopCount = packet.hopCount,

            location = LocationDto(
                latitude = packet.latitude,
                longitude = packet.longitude
            )
        )

        return try {

            val response = ApiClient.apiService.sendSOS(request)
            val body = response.body()

            if (response.isSuccessful && body?.success == true) {

                android.util.Log.i("ResQNet-SOS", "SOS_CLOUD_SYNC_SUCCESS: messageId=${packet.messageId} status=SENT_CLOUD")
                updateTransmissionStatus(
                    packet.messageId,
                    "SENT_CLOUD"
                )

                logEvent(
                    packet.messageId,
                    "SENT",
                    "Cloud sync success",
                    packet.hopCount
                )

                try {
                    AnalyticsRepository(context, database).uploadUnsyncedAnalytics()
                } catch (_: Exception) {
                }

                true

            } else {

                val reason = if (!response.isSuccessful) {
                    "Cloud sync failed: HTTP ${response.code()}"
                } else {
                    "Cloud sync rejected: ${body?.message ?: "success=false"}"
                }

                android.util.Log.w("ResQNet-SOS", "SOS_CLOUD_SYNC_FAILED: messageId=${packet.messageId} reason=$reason")

                logEvent(
                    packet.messageId,
                    "DROPPED",
                    reason,
                    packet.hopCount
                )

                try {
                    AnalyticsRepository(context, database).uploadUnsyncedAnalytics()
                } catch (_: Exception) {
                }

                false
            }

        } catch (e: Exception) {

            android.util.Log.e("ResQNet-SOS", "SOS_CLOUD_SYNC_EXCEPTION: messageId=${packet.messageId}: ${e.message}", e)
            logEvent(
                packet.messageId,
                "DROPPED",
                "Cloud error: ${e.message}",
                packet.hopCount
            )

            false
        }
    }

    private suspend fun logEvent(
        messageId: String,
        type: String,
        reason: String,
        hop: Int
    ) {
        packetLogDao.insert(
            PacketLogEntity(
                messageId = messageId,
                eventType = type,
                reason = reason,
                hopCount = hop
            )
        )
    }
}