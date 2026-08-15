package com.resqnet.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Sensor-based emergency trigger events (accelerometer, etc.). */
@Entity(tableName = "sensor_trigger_events")
data class SensorTriggerEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sensorType: String,
    val magnitude: Float,
    val triggeredSosId: String?,
    val timestamp: Long = System.currentTimeMillis()
)
