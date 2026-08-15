package com.resqnet.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.resqnet.ResQNetApplication
import com.resqnet.database.entities.SensorTriggerEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accelerometer-based fall/impact detection for silent emergency triggering.
 */
class EmergencySensorMonitor(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var lastTriggerTime = 0L
    private val impactThreshold = 25f // m/s² approximate
    private val cooldownMs = 60_000L

    fun start() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = kotlin.math.sqrt(x * x + y * y + z * z)

        if (magnitude > impactThreshold && System.currentTimeMillis() - lastTriggerTime > cooldownMs) {
            lastTriggerTime = System.currentTimeMillis()
            scope.launch { onImpactDetected(magnitude) }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private suspend fun onImpactDetected(magnitude: Float) {
        val app = ResQNetApplication.get(context.applicationContext as android.app.Application)
        app.database.sensorTriggerDao().insert(
            SensorTriggerEventEntity(
                sensorType = "ACCELEROMETER",
                magnitude = magnitude,
                triggeredSosId = null
            )
        )
        // High-impact events may warrant SOS in future AI-gated logic
    }
}
