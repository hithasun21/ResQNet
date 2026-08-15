package com.resqnet.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.resqnet.database.dao.*
import com.resqnet.database.entities.*

/**
 * Central Room database for ResQNet offline-first disaster communication.
 * Supports SOS storage, DTN queue, mesh node registry, and analytics logs.
 */
@Database(
    entities = [
        SOSPacketEntity::class,
        NodeDeviceEntity::class,
        PacketLogEntity::class,
        PendingQueueEntity::class,
        VoiceTriggerEventEntity::class,
        SensorTriggerEventEntity::class,
        ProcessedPacketCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ResQNetDatabase : RoomDatabase() {
    abstract fun sosPacketDao(): SOSPacketDao
    abstract fun nodeDeviceDao(): NodeDeviceDao
    abstract fun packetLogDao(): PacketLogDao
    abstract fun pendingQueueDao(): PendingQueueDao
    abstract fun voiceTriggerDao(): VoiceTriggerDao
    abstract fun sensorTriggerDao(): SensorTriggerDao
    abstract fun processedPacketCacheDao(): ProcessedPacketCacheDao

    companion object {
        @Volatile
        private var INSTANCE: ResQNetDatabase? = null

        fun getInstance(context: Context): ResQNetDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQNetDatabase::class.java,
                    "resqnet.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
