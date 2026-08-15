package com.resqnet.workers

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

/** Schedules background workers for DTN retry and location updates. */
object WorkManagerScheduler {
    fun scheduleAll(context: Context) {
        val retryRequest = PeriodicWorkRequestBuilder<PacketRetryWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()

        val locationRequest = PeriodicWorkRequestBuilder<LocationUpdateWorker>(30, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "packet_retry",
            ExistingPeriodicWorkPolicy.KEEP,
            retryRequest
        )
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "location_update",
            ExistingPeriodicWorkPolicy.KEEP,
            locationRequest
        )
    }
}
