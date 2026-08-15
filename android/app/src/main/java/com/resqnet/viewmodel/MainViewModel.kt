package com.resqnet.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.resqnet.ResQNetApplication
import com.resqnet.models.ConnectionState
import com.resqnet.models.PacketPriority
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = ResQNetApplication.get(application)

    val connectionState = app.meshRepository.connectionState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConnectionState())

    private val _sosState = MutableLiveData<SosUiState>(SosUiState.Idle)
    val sosState: LiveData<SosUiState> = _sosState

    private val _ackMessage = MutableLiveData<String?>()
    val ackMessage: LiveData<String?> = _ackMessage

    fun triggerManualSOS() {
        viewModelScope.launch {
            _sosState.value = SosUiState.Sending
            val result = app.sosRepository.triggerSOS(
                priority = PacketPriority.HIGH,
                voiceDetected = false,
                silentMode = false
            )
            result.fold(
                onSuccess = { packet ->
                    val sent = app.meshRepository.broadcastSOS(packet)
                    if (app.connectivityMonitor.hasInternet.value) {
                        app.sosRepository.syncToCloud(packet)
                    }
                    _sosState.value = if (sent) SosUiState.Success(packet.messageId)
                    else SosUiState.Queued(packet.messageId)
                },
                onFailure = { e ->
                    _sosState.value = SosUiState.Failed(e.message ?: "Unknown error")
                }
            )
        }
    }

    fun checkAcknowledgement(messageId: String) {
        viewModelScope.launch {
            try {
                val response = com.resqnet.api.ApiClient.apiService.getAcknowledgement(messageId)
                if (response.isSuccessful && response.body()?.acknowledged == true) {
                    _ackMessage.value = "Rescue unit ${response.body()?.rescueUnitId} ETA ${response.body()?.etaMinutes} min"
                }
            } catch (_: Exception) { }
        }
    }

    sealed class SosUiState {
        object Idle : SosUiState()
        object Sending : SosUiState()
        data class Success(val messageId: String) : SosUiState()
        data class Queued(val messageId: String) : SosUiState()
        data class Failed(val error: String) : SosUiState()
    }
}
