package com.resqnet.utils

import android.content.Context
import android.provider.Settings
import java.util.UUID

/**
 * Provides stable device identifier for mesh routing and backend sync.
 */
object DeviceIdProvider {
    private const val PREFS = "resqnet_device"
    private const val KEY_ID = "device_id"

    fun getDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ID, null) ?: run {
            val androidId = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            )
            val id = "RN-${androidId?.take(8) ?: UUID.randomUUID().toString().take(8)}"
            prefs.edit().putString(KEY_ID, id).apply()
            id
        }
    }
}
