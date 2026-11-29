package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.SOSPacketEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SOSPacketDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(packet: SOSPacketEntity)

    @Update
    suspend fun update(packet: SOSPacketEntity)

    @Query("SELECT * FROM sos_packets ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SOSPacketEntity>>

    @Query("SELECT * FROM sos_packets WHERE messageId = :id")
    suspend fun getById(id: String): SOSPacketEntity?

    @Query("SELECT * FROM sos_packets WHERE messageId = :id")
    fun observeById(id: String): Flow<SOSPacketEntity?>

    @Query("SELECT * FROM sos_packets WHERE transmissionStatus = :status ORDER BY timestamp DESC")
    suspend fun getByStatus(status: String): List<SOSPacketEntity>

    @Query("UPDATE sos_packets SET transmissionStatus = :status WHERE messageId = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE sos_packets SET transmissionStatus = 'SENT_MESH' WHERE messageId = :id AND transmissionStatus = 'PENDING'")
    suspend fun markSentMeshIfPending(id: String)

    @Query("UPDATE sos_packets SET transmissionStatus = 'ACKNOWLEDGED' WHERE messageId = :id")
    suspend fun markAcknowledged(id: String)

    @Query("UPDATE sos_packets SET transmissionStatus = 'FAILED' WHERE messageId = :id AND transmissionStatus IN ('PENDING', 'SENT_MESH')")
    suspend fun markFailedIfUnacknowledged(id: String)
}
