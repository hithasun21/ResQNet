package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.ProcessedPacketCacheEntity

@Dao
interface ProcessedPacketCacheDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(cache: ProcessedPacketCacheEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM processed_packet_cache WHERE messageId = :id OR payloadHash = :hash)")
    suspend fun isDuplicate(id: String, hash: String): Boolean

    @Query("DELETE FROM processed_packet_cache WHERE processedAt < :cutoff")
    suspend fun purgeOlderThan(cutoff: Long)
}
