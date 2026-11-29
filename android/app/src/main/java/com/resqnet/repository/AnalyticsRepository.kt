package com.resqnet.repository

import android.content.Context
import com.resqnet.api.ApiClient
import com.resqnet.api.dto.AnalyticsLogDto
import com.resqnet.api.dto.AnalyticsUploadRequest
import com.resqnet.api.dto.MeshStatsDto
import com.resqnet.database.ResQNetDatabase
import com.resqnet.utils.DeviceIdProvider

/** Packet delivery analytics for dashboard Chart.js integration. */
class AnalyticsRepository(
    context: Context,
    private val database: ResQNetDatabase
) {
    private val packetLogDao = database.packetLogDao()
    private val nodeDao = database.nodeDeviceDao()
    private val deviceId = DeviceIdProvider.getDeviceId(context)

    fun observeDropCount() = packetLogDao.observeDropCount()
    fun observeLogs() = packetLogDao.observeRecent(200)

    suspend fun uploadUnsyncedAnalytics(): Boolean {
        val logs = packetLogDao.getUnsynced(50)
        if (logs.isEmpty()) return true

        val dtoLogs = logs.map {
            AnalyticsLogDto(
                messageId = it.messageId,
                eventType = it.eventType,
                reason = it.reason,
                hopCount = it.hopCount,
                timestamp = it.timestamp
            )
        }

        val nodes = nodeDao.getAll()
        val avgRel = if (nodes.isNotEmpty()) {
            nodes.map { it.reliabilityScore }.average().toFloat()
        } else {
            0f
        }

        val request = AnalyticsUploadRequest(
            deviceId = deviceId,
            logs = dtoLogs,
            meshStats = MeshStatsDto(
                peerCount = nodes.size,
                packetsSent = logs.count { it.eventType == "SENT" },
                packetsDropped = logs.count { it.eventType == "DROPPED" },
                avgReliability = avgRel
            )
        )

        return try {
            val response = ApiClient.apiService.uploadAnalytics(request)
            if (response.isSuccessful) {
                packetLogDao.markSynced(logs.map { it.id })
                true
            } else false
        } catch (_: Exception) {
            false
        }
    }
}
