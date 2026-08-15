package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.PacketLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PacketLogDao {
    @Insert
    suspend fun insert(log: PacketLogEntity): Long

    @Query("SELECT * FROM packet_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<PacketLogEntity>>

    @Query("SELECT * FROM packet_logs WHERE syncedToCloud = 0 ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getUnsynced(limit: Int = 50): List<PacketLogEntity>

    @Query("UPDATE packet_logs SET syncedToCloud = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM packet_logs WHERE eventType = 'DROPPED'")
    fun observeDropCount(): Flow<Int>
}
