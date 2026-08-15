package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Log of voice-based SOS trigger events for research analytics. */
@Entity(tableName = "voice_trigger_events")
data class VoiceTriggerEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val detectedPhrase: String,
    val confidence: Float,
    val triggeredSosId: String?,
    val timestamp: Long = System.currentTimeMillis()
)
