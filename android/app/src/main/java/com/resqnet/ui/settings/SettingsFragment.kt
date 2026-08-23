package com.resqnet.ui.settings

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.resqnet.api.ApiClient
import com.resqnet.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: SharedPreferences

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        prefs = requireContext().getSharedPreferences(
            "resqnet_settings",
            0
        )

        binding.switchVoice.isChecked =
            prefs.getBoolean("voice_monitoring", true)

        binding.switchSilent.isChecked =
            prefs.getBoolean("silent_sos", false)

        binding.etApiUrl.setText(
            prefs.getString(
                "api_url",
                "https://disaster-backend-tls2.onrender.com/"
            )
        )

        binding.btnSave.setOnClickListener {

            val apiUrl = binding.etApiUrl.text
                .toString()
                .trim()

            if (apiUrl.isBlank()) {
                binding.tvSaveStatus.text = "Please enter a valid API URL"
                return@setOnClickListener
            }

            prefs.edit()
                .putBoolean(
                    "voice_monitoring",
                    binding.switchVoice.isChecked
                )
                .putBoolean(
                    "silent_sos",
                    binding.switchSilent.isChecked
                )
                .putString(
                    "api_url",
                    apiUrl
                )
                .apply()

            try {
                ApiClient.refresh()

                binding.tvSaveStatus.text =
                    "Settings saved • API connected"
            } catch (e: Exception) {
                binding.tvSaveStatus.text =
                    "Settings saved • API refresh failed"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}