package com.resqnet.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.resqnet.ResQNetApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Periodic background location refresh for disaster intelligence context. */
class LocationUpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ResQNetApplication
        return try {
            withTimeoutOrNull(15_000) {
                app.locationRepository.locationFlow(5_000).first()
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
