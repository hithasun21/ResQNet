package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.VoiceTriggerEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceTriggerDao {
    @Insert
    suspend fun insert(event: VoiceTriggerEventEntity): Long

    @Query("SELECT * FROM voice_trigger_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<VoiceTriggerEventEntity>>

    @Query("UPDATE voice_trigger_events SET triggeredSosId = :sosId WHERE detectedPhrase = :phrase AND triggeredSosId IS NULL")
    suspend fun updateTriggeredSosId(phrase: String, sosId: String)
}

