package com.resqnet.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Real-time GPS via FusedLocationProvider with accuracy metadata. */
class LocationRepository(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    private val _isGpsAcquired = kotlinx.coroutines.flow.MutableStateFlow(isGpsEnabled())
    val isGpsAcquired: kotlinx.coroutines.flow.StateFlow<Boolean> = _isGpsAcquired

    fun isGpsEnabled(): Boolean {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager ?: return false
        return try {
            lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }

    data class LocationUpdate(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val timestamp: Long
    )

    @SuppressLint("MissingPermission")
    fun locationFlow(intervalMs: Long = 10_000L): Flow<LocationUpdate> = callbackFlow {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs / 2)
            .setWaitForAccurateLocation(true)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { loc ->
                    _isGpsAcquired.value = true
                    trySend(
                        LocationUpdate(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracyMeters = loc.accuracy,
                            timestamp = loc.time
                        )
                    )
                }
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        awaitClose { fusedClient.removeLocationUpdates(callback) }
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastLocation(): LocationUpdate? {
        return try {
            val loc = fusedClient.lastLocation.await()
            if (loc != null) {
                _isGpsAcquired.value = true
                LocationUpdate(loc.latitude, loc.longitude, loc.accuracy, loc.time)
            } else {
                val current = fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                if (current != null) {
                    _isGpsAcquired.value = true
                    LocationUpdate(current.latitude, current.longitude, current.accuracy, current.time)
                } else {
                    // DATA HONESTY (Phase 5 Step 1): no valid device fix.
                    // Do NOT substitute fallback coordinates — return null so the
                    // SOS flow fails cleanly instead of sending fabricated location.
                    _isGpsAcquired.value = isGpsEnabled()
                    null
                }
            }
        } catch (_: Exception) {
            // DATA HONESTY (Phase 5 Step 1): exception while acquiring fix.
            // Never return fabricated coordinates; caller must treat null as
            // "valid GPS unavailable" and must not report SOS as sent.
            _isGpsAcquired.value = isGpsEnabled()
            null
        }
    }
}
