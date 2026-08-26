package com.resqnet.viewmodel

import android.app.Application
import android.util.Log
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
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ConnectionState()
        )

    private val _sosState = MutableLiveData<SosUiState>(SosUiState.Idle)
    val sosState: LiveData<SosUiState> = _sosState

    private val _ackMessage = MutableLiveData<String?>()
    val ackMessage: LiveData<String?> = _ackMessage

    fun triggerManualSOS() {

        viewModelScope.launch {

            _sosState.value = SosUiState.Sending

            Log.d("ResQNetSOS", "SOS button pressed")

            val result = app.sosRepository.triggerSOS(
                priority = PacketPriority.HIGH,
                voiceDetected = false,
                silentMode = false
            )

            result.fold(

                onSuccess = { packet ->

                    Log.d(
                        "ResQNetSOS",
                        "SOS packet created: ${packet.messageId}"
                    )

                    // -------------------------------------------------
                    // 1. Try mesh transmission
                    // -------------------------------------------------

                    val meshSent = try {
                        app.meshRepository.broadcastSOS(packet)
                    } catch (e: Exception) {
                        Log.e(
                            "ResQNetSOS",
                            "Mesh transmission failed",
                            e
                        )
                        false
                    }

                    Log.d(
                        "ResQNetSOS",
                        "Mesh transmission result: $meshSent"
                    )

                    // -------------------------------------------------
                    // 2. Try cloud transmission when internet exists
                    // -------------------------------------------------

                    var cloudSent = false

                    if (app.connectivityMonitor.hasInternet.value) {

                        Log.d(
                            "ResQNetSOS",
                            "Internet available. Sending SOS to FastAPI..."
                        )

                        cloudSent = app.sosRepository.syncToCloud(packet)

                        Log.d(
                            "ResQNetSOS",
                            "FastAPI transmission result: $cloudSent"
                        )

                    } else {

                        Log.d(
                            "ResQNetSOS",
                            "Internet unavailable. Keeping SOS in DTN queue."
                        )
                    }

                    // -------------------------------------------------
                    // 3. Determine final UI state
                    // -------------------------------------------------

                    when {

                        cloudSent -> {

                            Log.d(
                                "ResQNetSOS",
                                "SOS successfully sent to FastAPI"
                            )

                            _sosState.value =
                                SosUiState.Success(packet.messageId)

                            checkAcknowledgement(packet.messageId)
                        }

                        meshSent -> {

                            Log.d(
                                "ResQNetSOS",
                                "SOS successfully transmitted through mesh"
                            )

                            _sosState.value =
                                SosUiState.Success(packet.messageId)

                        }

                        else -> {

                            Log.d(
                                "ResQNetSOS",
                                "SOS could not be transmitted. Remaining in DTN queue."
                            )

                            _sosState.value =
                                SosUiState.Queued(packet.messageId)
                        }
                    }
                },

                onFailure = { error ->

                    Log.e(
                        "ResQNetSOS",
                        "Failed to create SOS packet",
                        error
                    )

                    _sosState.value =
                        SosUiState.Failed(
                            error.message ?: "Unknown error"
                        )
                }
            )
        }
    }

    fun checkAcknowledgement(messageId: String) {

        viewModelScope.launch {

            try {

                val response =
                    com.resqnet.api.ApiClient.apiService
                        .getAcknowledgement(messageId)

                if (
                    response.isSuccessful &&
                    response.body()?.acknowledged == true
                ) {

                    _ackMessage.value =
                        "Rescue unit ${response.body()?.rescueUnitId} " +
                                "ETA ${response.body()?.etaMinutes} min"
                }

            } catch (e: Exception) {

                Log.e(
                    "ResQNetSOS",
                    "Acknowledgement request failed",
                    e
                )
            }
        }
    }

    sealed class SosUiState {

        object Idle : SosUiState()

        object Sending : SosUiState()

        data class Success(
            val messageId: String
        ) : SosUiState()

        data class Queued(
            val messageId: String
        ) : SosUiState()

        data class Failed(
            val error: String
        ) : SosUiState()
    }
}