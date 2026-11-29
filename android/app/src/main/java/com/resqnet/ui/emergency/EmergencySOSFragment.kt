package com.resqnet.ui.emergency

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.resqnet.databinding.FragmentEmergencySosBinding
import com.resqnet.viewmodel.MainViewModel
import kotlinx.coroutines.launch

/** Emergency SOS screen with large trigger button and status indicators. */
class EmergencySOSFragment : Fragment() {

    private var _binding: FragmentEmergencySosBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEmergencySosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val disasterTypes = arrayOf("SOS", "FLOOD", "EARTHQUAKE", "FIRE", "CYCLONE")
        val adapter = android.widget.ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            disasterTypes
        )
        binding.spinnerDisasterType.adapter = adapter

        binding.btnSOS.setOnClickListener {
            val selectedType = binding.spinnerDisasterType.selectedItem?.toString() ?: "SOS"
            viewModel.triggerManualSOS(selectedType)
        }

        viewModel.sosState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is MainViewModel.SosUiState.Idle -> {
                    binding.progressSOS.isVisible = false
                    binding.tvSOSStatus.text = "Ready"
                }
                is MainViewModel.SosUiState.Sending -> {
                    binding.progressSOS.isVisible = true
                    binding.tvSOSStatus.text = "Transmitting SOS..."
                }
                is MainViewModel.SosUiState.Queued -> {
                    binding.progressSOS.isVisible = false
                    binding.tvSOSStatus.text = "Queued (DTN): ${state.messageId.take(8)}"
                }
                is MainViewModel.SosUiState.Relayed -> {
                    binding.progressSOS.isVisible = false
                    binding.tvSOSStatus.text = "Relayed / In Transit: ${state.messageId.take(8)}"
                }
                is MainViewModel.SosUiState.Delivered -> {
                    binding.progressSOS.isVisible = false
                    binding.tvSOSStatus.text = "Delivered: ${state.messageId.take(8)}"
                    viewModel.checkAcknowledgement(state.messageId)
                }
                is MainViewModel.SosUiState.Failed -> {
                    binding.progressSOS.isVisible = false
                    binding.tvSOSStatus.text = "Failed: ${state.error}"
                }
                null -> {}
            }
        }

        viewModel.ackMessage.observe(viewLifecycleOwner) { ack ->
            binding.tvAcknowledgement.isVisible = ack != null
            binding.tvAcknowledgement.text = ack ?: ""
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.connectionState.collect { state ->
                        binding.tvMeshCount.text = "Mesh Nodes: ${state.meshPeerCount}"
                        binding.tvGpsStatus.text = if (state.gpsEnabled) "GPS: Active" else "GPS: Acquiring..."
                        binding.tvOfflineMode.isVisible = !state.hasInternet
                        binding.tvConnectionMode.text = when (state.transmissionMode) {
                            com.resqnet.models.TransmissionMode.MESH_ONLY -> "Mode: Offline Mesh"
                            com.resqnet.models.TransmissionMode.INTERNET_GATEWAY -> "Mode: Internet Gateway"
                            com.resqnet.models.TransmissionMode.HYBRID -> "Mode: Hybrid"
                        }
                        binding.tvPendingPackets.text = "Pending: ${state.pendingPacketCount}"
                    }
                }

                launch {
                    val prefs = requireContext().getSharedPreferences("resqnet_settings", android.content.Context.MODE_PRIVATE)
                    val voiceEnabled = prefs.getBoolean("voice_monitoring", true)
                    if (!voiceEnabled) {
                        binding.tvVoiceStatus.text = "🎤 Voice monitoring disabled in Settings"
                    } else {
                        viewModel.voiceSoSState.collect { state ->
                            binding.tvVoiceStatus.text = when (state) {
                                is MainViewModel.VoiceSoSState.Idle -> "🎤 Voice monitoring active"
                                is MainViewModel.VoiceSoSState.Listening -> "🎤 Voice monitoring active"
                                is MainViewModel.VoiceSoSState.Candidate -> "⚠️ Emergency phrase heard — say again to confirm"
                                is MainViewModel.VoiceSoSState.Cooldown -> "⏳ Voice SOS cooldown active"
                                is MainViewModel.VoiceSoSState.RequestingPermission -> "🎤 Mic permission needed"
                                is MainViewModel.VoiceSoSState.PermissionDenied -> "🎤 Mic permission denied"
                                is MainViewModel.VoiceSoSState.Error -> "🎤 Voice SOS: ${state.message}"
                            }
                        }
                    }
                }

                launch {
                    viewModel.voiceSOSStatus.collect { status ->
                        if (status.isNotBlank()) {
                            binding.tvVoiceStatus.text = status
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
