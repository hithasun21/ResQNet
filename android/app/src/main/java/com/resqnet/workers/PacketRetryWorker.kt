package com.resqnet.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.resqnet.ResQNetApplication

/**
 * WorkManager worker for DTN packet retry when connectivity or peers become available.
 */
class PacketRetryWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ResQNetApplication
        val sent = app.meshRepository.dtnQueueManager.processRetryBatch()

        // Cloud sync for gateway nodes
        if (app.connectivityMonitor.hasInternet.value) {
            app.analyticsRepository.uploadUnsyncedAnalytics()
            val pending = app.database.sosPacketDao().getByStatus("PENDING")
            pending.forEach { entity ->
                val packet = com.resqnet.data.mappers.EntityMappers.entityToMeshPacket(entity)
                app.sosRepository.syncToCloud(packet)
            }
        }

        return if (sent >= 0) Result.success() else Result.retry()
    }
}
