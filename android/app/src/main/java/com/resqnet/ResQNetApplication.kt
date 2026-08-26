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

    override fun onCreate() {
        super.onCreate()

        /*
         * ---------------------------------------------------------
         * API CLIENT
         * ---------------------------------------------------------
         */
        ApiClient.initialize(this)

        /*
         * ---------------------------------------------------------
         * DATABASE
         * ---------------------------------------------------------
         */
        database = ResQNetDatabase.getInstance(this)

        /*
         * ---------------------------------------------------------
         * CONNECTIVITY MONITOR
         * ---------------------------------------------------------
         */
        connectivityMonitor =
            ConnectivityMonitor(this).also {
                it.start()
            }

        /*
         * ---------------------------------------------------------
         * LOCATION
         * ---------------------------------------------------------
         */
        locationRepository =
            LocationRepository(this)

        /*
         * ---------------------------------------------------------
         * MESH / DTN DEPENDENCIES
         * ---------------------------------------------------------
         */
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

        /*
         * ---------------------------------------------------------
         * DTN QUEUE MANAGER
         * ---------------------------------------------------------
         *
         * The queue manager receives two callbacks:
         *
         * 1. hasInternet()
         *    -> tells DTN whether cloud delivery can be attempted.
         *
         * 2. cloudSync(packet)
         *    -> sends a queued packet through SOSRepository.
         *
         * These callbacks avoid a circular dependency between
         * SOSRepository and DtnQueueManager.
         */
        lateinit var dtnQueueManager: DtnQueueManager

        dtnQueueManager = DtnQueueManager(
            pendingQueueDao = database.pendingQueueDao(),
            forwardingEngine = forwardingEngine,
            socketManager = socketManager,
            hasInternet = {
                connectivityMonitor.hasInternet.value
            },
            cloudSync = { packet ->
                sosRepository.syncToCloud(packet)
            }
        )

        /*
         * ---------------------------------------------------------
         * SOS REPOSITORY
         * ---------------------------------------------------------
         */
        sosRepository =
            SOSRepository(
                context = this,
                database = database,
                dtnQueueManager = dtnQueueManager,
                locationRepository = locationRepository
            )

        /*
         * ---------------------------------------------------------
         * MESH REPOSITORY
         * ---------------------------------------------------------
         */
        meshRepositoryReference =
            MeshRepository(
                context = this,
                database = database,
                sosRepository = sosRepository,
                connectivityMonitor = connectivityMonitor,
                socketManager = socketManager,
                dtnQueueManager = dtnQueueManager,
                forwardingEngine = forwardingEngine
            )

        meshRepository =
            meshRepositoryReference

        /*
         * ---------------------------------------------------------
         * ANALYTICS
         * ---------------------------------------------------------
         */
        analyticsRepository =
            AnalyticsRepository(
                this,
                database
            )

        /*
         * ---------------------------------------------------------
         * NOTIFICATION CHANNELS
         * ---------------------------------------------------------
         */
        com.resqnet.utils.NotificationHelper
            .createChannels(this)
    }

    companion object {

        fun get(app: Application): ResQNetApplication =
            app as ResQNetApplication
    }
}
