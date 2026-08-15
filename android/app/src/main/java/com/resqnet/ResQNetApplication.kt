package com.resqnet

import android.app.Application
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
 * Application entry point with manual dependency graph for MVVM + Repository pattern.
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
        database = ResQNetDatabase.getInstance(this)
        connectivityMonitor = ConnectivityMonitor(this).also { it.start() }
        locationRepository = LocationRepository(this)

        val forwardingEngine = MeshForwardingEngine(this)
        val socketManager = MeshSocketManager { packet, peerHost ->
            meshRepository.handleIncomingPacket(packet, peerHost)
        }

        val dtnQueueManager = DtnQueueManager(
            database.pendingQueueDao(),
            forwardingEngine,
            socketManager
        )

        sosRepository = SOSRepository(
            context = this,
            database = database,
            dtnQueueManager = dtnQueueManager,
            locationRepository = locationRepository
        )

        meshRepository = MeshRepository(
            context = this,
            database = database,
            sosRepository = sosRepository,
            connectivityMonitor = connectivityMonitor,
            socketManager = socketManager,
            dtnQueueManager = dtnQueueManager,
            forwardingEngine = forwardingEngine
        )

        analyticsRepository = AnalyticsRepository(this, database)
        com.resqnet.utils.NotificationHelper.createChannels(this)
    }

    companion object {
        fun get(app: Application): ResQNetApplication = app as ResQNetApplication
    }
}
