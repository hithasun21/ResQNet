package com.resqnet.ui.main

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.resqnet.R
import com.resqnet.ResQNetApplication
import com.resqnet.databinding.ActivityMainBinding
import com.resqnet.services.MeshCommunicationService
import com.resqnet.services.VoiceMonitoringService
import com.resqnet.ui.emergency.EmergencySOSFragment
import com.resqnet.ui.mesh.MeshMonitorFragment
import com.resqnet.ui.settings.SettingsFragment
import com.resqnet.workers.WorkManagerScheduler
import kotlinx.coroutines.launch

/**
 * Main dashboard hosting bottom navigation across ResQNet screens.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WorkManagerScheduler.scheduleAll(this)
        startMeshService()

        // Start voice service only when enabled by the user (Settings toggle: voice_monitoring).
        // Default is true (enabled). Users can disable in Settings to silence microphone access.
        val prefs = getSharedPreferences("resqnet_settings", MODE_PRIVATE)
        val voiceEnabled = prefs.getBoolean("voice_monitoring", true)
        if (voiceEnabled) {
            android.util.Log.i("ResQNet-VoiceSOS", "Voice monitoring enabled in settings — starting VoiceMonitoringService")
            startVoiceService()
        } else {
            android.util.Log.i("ResQNet-VoiceSOS", "Voice monitoring disabled in settings — VoiceMonitoringService not started")
        }

        if (savedInstanceState == null) {
            val navigateTo = intent?.getStringExtra("extra_navigate_to")
            if (navigateTo == "mesh") {
                binding.bottomNav.selectedItemId = R.id.nav_mesh
            } else {
                supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, EmergencySOSFragment())
                    .commit()
            }
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val fragment = when (item.itemId) {
                R.id.nav_sos -> EmergencySOSFragment()
                R.id.nav_mesh -> MeshMonitorFragment()
                R.id.nav_settings -> SettingsFragment()
                else -> EmergencySOSFragment()
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit()
            true
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        val navigateTo = intent?.getStringExtra("extra_navigate_to")
        if (navigateTo == "mesh") {
            binding.bottomNav.selectedItemId = R.id.nav_mesh
        } else if (navigateTo == "sos") {
            binding.bottomNav.selectedItemId = R.id.nav_sos
        }
    }

    private fun startMeshService() {
        val intent = Intent(this, MeshCommunicationService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun startVoiceService() {
        val intent = Intent(this, VoiceMonitoringService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}

