package com.resqnet.database.dao

import androidx.room.*
import com.resqnet.database.entities.SensorTriggerEventEntity

@Dao
interface SensorTriggerDao {
    @Insert
    suspend fun insert(event: SensorTriggerEventEntity): Long
}
