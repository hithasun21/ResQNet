package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.NodeDeviceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NodeDeviceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(node: NodeDeviceEntity)

    @Query("SELECT * FROM node_devices ORDER BY lastSeenTimestamp DESC")
    fun observeAll(): Flow<List<NodeDeviceEntity>>

    @Query("SELECT * FROM node_devices")
    suspend fun getAll(): List<NodeDeviceEntity>

    @Query("SELECT * FROM node_devices WHERE isGateway = 1 LIMIT 1")
    suspend fun getGatewayNode(): NodeDeviceEntity?

    @Query("SELECT COUNT(*) FROM node_devices")
    fun observeCount(): Flow<Int>

    @Query("UPDATE node_devices SET reliabilityScore = :score, totalPacketsRelayed = totalPacketsRelayed + 1 WHERE deviceId = :id")
    suspend fun incrementRelaySuccess(id: String, score: Float)

    @Query("UPDATE node_devices SET totalPacketsDropped = totalPacketsDropped + 1, reliabilityScore = :score WHERE deviceId = :id")
    suspend fun incrementDrop(id: String, score: Float)
}
