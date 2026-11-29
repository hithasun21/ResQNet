package com.resqnet

import android.app.Application
import com.resqnet.api.ApiClient
import com.resqnet.data.LocationRepository
import com.resqnet.database.ResQNetDatabase
import com.resqnet.mesh.MeshForwardingEngine
import com.resqnet.mesh.MeshSocketManager
import com.resqnet.mesh.dtn.DtnQueueManager
import com.resqnet.networking.ConnectivityMonitor
import com.resqnet.repository.AnalyticsRepository
import com.resqnet.repository.MeshRepository
import com.resqnet.repository.SOSRepository
import com.resqnet.workers.DtnRetryWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Application entry point with manual dependency graph
 * for MVVM + Repository pattern.
 */
class ResQNetApplication : Application() {

    lateinit var database: ResQNetDatabase
        private set

    lateinit var connectivityMonitor: ConnectivityMonitor
        private set

    lateinit var locationRepository: LocationRepository
        private set

    lateinit var meshRepository: MeshRepository
        private set

    lateinit var sosRepository: SOSRepository
        private set

    lateinit var analyticsRepository: AnalyticsRepository
        private set

    lateinit var dtnQueueManager: DtnQueueManager
        private set

    override fun onCreate() {
        super.onCreate()

        // ---------------------------------------------------------
        // API CLIENT
        // ---------------------------------------------------------
        ApiClient.initialize(this)

        // ---------------------------------------------------------
        // DATABASE
        // ---------------------------------------------------------
        database = ResQNetDatabase.getInstance(this)

        // ---------------------------------------------------------
        // CONNECTIVITY MONITOR
        // ---------------------------------------------------------
        connectivityMonitor =
            ConnectivityMonitor(this).also {
                it.start()
            }

        // ---------------------------------------------------------
        // LOCATION
        // ---------------------------------------------------------
        locationRepository =
            LocationRepository(this)

        // ---------------------------------------------------------
        // MESH / DTN DEPENDENCIES
        // ---------------------------------------------------------
        val forwardingEngine =
            MeshForwardingEngine(this)

        lateinit var meshRepositoryReference: MeshRepository

        val socketManager =
            MeshSocketManager { packet, peerHost ->
                meshRepositoryReference.handleIncomingPacket(
                    packet,
                    peerHost
                )
            }

        // ---------------------------------------------------------
        // DTN QUEUE MANAGER
        // ---------------------------------------------------------
        dtnQueueManager = DtnQueueManager(
            pendingQueueDao = database.pendingQueueDao(),
            forwardingEngine = forwardingEngine,
            socketManager = socketManager,
            hasInternet = {
                connectivityMonitor.hasInternet.value
            },
            cloudSync = { packet ->
                sosRepository.syncToCloud(packet)
            },
            onMeshRelayed = { packet ->
                sosRepository.markSentMeshIfPending(packet.messageId)
            },
            onCloudDelivered = { packet ->
                meshRepositoryReference.handleCloudDeliveryConfirmed(packet)
            },
            onPacketExpired = { packet ->
                sosRepository.markFailedIfUnacknowledged(packet.messageId)
            }
        )

        // ---------------------------------------------------------
        // SOS REPOSITORY
        // ---------------------------------------------------------
        sosRepository =
            SOSRepository(
                context = this,
                database = database,
                dtnQueueManager = dtnQueueManager,
                locationRepository = locationRepository
            )

        // ---------------------------------------------------------
        // MESH REPOSITORY
        // ---------------------------------------------------------
        meshRepositoryReference =
            MeshRepository(
                context = this,
                database = database,
                sosRepository = sosRepository,
                connectivityMonitor = connectivityMonitor,
                socketManager = socketManager,
                dtnQueueManager = dtnQueueManager,
                forwardingEngine = forwardingEngine,
                locationRepository = locationRepository
            )

        meshRepository =
            meshRepositoryReference

        // ---------------------------------------------------------
        // ANALYTICS
        // ---------------------------------------------------------
        analyticsRepository =
            AnalyticsRepository(
                this,
                database
            )

        // ---------------------------------------------------------
        // NOTIFICATION CHANNELS
        // ---------------------------------------------------------
        com.resqnet.utils.NotificationHelper
            .createChannels(this)

        // ---------------------------------------------------------
        // START DTN BACKGROUND RETRY & REACTIVE ONLINE FLUSH
        // ---------------------------------------------------------
        scheduleDtnRetryWorker()
        meshRepository.wifiDirectManager.start()

        CoroutineScope(Dispatchers.IO).launch {
            connectivityMonitor.hasInternet.collect { online ->
                if (online) {
                    try {
                        dtnQueueManager.processRetryBatch()
                        analyticsRepository.uploadUnsyncedAnalytics()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    /**
     * Schedules periodic background processing of the DTN queue.
     *
     * WorkManager guarantees that Android can restart this work
     * when appropriate, even if the app is not currently open.
     */
    private fun scheduleDtnRetryWorker() {

        val request =
            PeriodicWorkRequestBuilder<DtnRetryWorker>(
                15,
                TimeUnit.MINUTES
            ).build()

        WorkManager
            .getInstance(this)
            .enqueueUniquePeriodicWork(
                "ResQNet_DTN_RETRY",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
    }

    companion object {

        fun get(app: Application): ResQNetApplication =
            app as ResQNetApplication
    }
}
