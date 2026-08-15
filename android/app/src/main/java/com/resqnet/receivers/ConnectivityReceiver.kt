package com.resqnet.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.resqnet.workers.PacketRetryWorker

/**
 * Triggers immediate DTN/cloud sync when internet connectivity is restored.
 */
class ConnectivityReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ConnectivityManager.CONNECTIVITY_ACTION) return
        val work = OneTimeWorkRequestBuilder<PacketRetryWorker>().build()
        WorkManager.getInstance(context).enqueue(work)
    }
}
