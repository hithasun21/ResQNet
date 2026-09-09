package com.resqnet.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.resqnet.ResQNetApplication

/**
 * Background worker responsible for retrying pending DTN packets.
 *
 * WorkManager periodically runs this worker.
 *
 * The worker asks DtnQueueManager to:
 *
 * 1. Remove expired packets.
 * 2. Try cloud delivery when internet is available.
 * 3. Try Wi-Fi Direct mesh delivery.
 * 4. Keep unsuccessful packets queued for another retry.
 */
class DtnRetryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val app =
                applicationContext.applicationContext as ResQNetApplication

            app.dtnQueueManager.processRetryBatch()

            if (app.connectivityMonitor.hasInternet.value) {
                try {
                    app.analyticsRepository.uploadUnsyncedAnalytics()
                } catch (_: Exception) {
                }
            }

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
