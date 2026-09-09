package com.resqnet.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.resqnet.ResQNetApplication
import com.resqnet.api.ApiClient
import com.resqnet.models.ConnectionState
import com.resqnet.models.PacketPriority
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val app =
        ResQNetApplication.get(application)

    val connectionState =
        app.meshRepository
            .connectionState
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                ConnectionState()
            )

    private val _sosState =
        MutableLiveData<SosUiState>(
            SosUiState.Idle
        )

    val sosState:
            LiveData<SosUiState> =
        _sosState

    private val _ackMessage =
        MutableLiveData<String?>()

    val ackMessage:
            LiveData<String?> =
        _ackMessage

    /**
     * Trigger a manual SOS.
     */
    fun triggerManualSOS(disasterType: String = "SOS") {

        viewModelScope.launch {

            _sosState.value =
                SosUiState.Sending

            Log.d(
                "ResQNetSOS",
                "SOS button pressed (type: $disasterType)"
            )

            val result =
                app.sosRepository.triggerSOS(
                    priority =
                        PacketPriority.HIGH,

                    voiceDetected =
                        false,

                    silentMode =
                        false,

                    disasterType =
                        disasterType
                )

            result.fold(

                onSuccess = { packet ->

                    Log.d(
                        "ResQNetSOS",
                        "SOS packet created: " +
                                packet.messageId
                    )

                    /*
                     * -------------------------------------------------
                     * 1. INTERNET FIRST
                     * -------------------------------------------------
                     *
                     * If this device has internet, it is already a
                     * gateway to the cloud.
                     */
                    if (
                        app.connectivityMonitor
                            .hasInternet
                            .value
                    ) {

                        Log.d(
                            "ResQNetSOS",
                            "Internet available. " +
                                    "Sending directly to FastAPI."
                        )

                        val cloudSent =
                            app.sosRepository
                                .syncToCloud(packet)

                        if (cloudSent) {

                            _sosState.value =
                                SosUiState.Success(
                                    packet.messageId
                                )

                            checkAcknowledgement(
                                packet.messageId
                            )

                            return@fold
                        }
                    }

                    /*
                     * -------------------------------------------------
                     * 2. MESH
                     * -------------------------------------------------
                     */
                    Log.d(
                        "ResQNetSOS",
                        "Trying Wi-Fi Direct mesh."
                    )

                    val meshSent =
                        try {

                            app.meshRepository
                                .broadcastSOS(packet)

                        } catch (exception: Exception) {

                            Log.e(
                                "ResQNetSOS",
                                "Mesh transmission failed",
                                exception
                            )

                            false
                        }

                    if (meshSent) {

                        Log.d(
                            "ResQNetSOS",
                            "SOS transmitted through mesh."
                        )

                        _sosState.value =
                            SosUiState.Success(
                                packet.messageId
                            )

                    } else {

                        /*
                         * -------------------------------------------------
                         * 3. DTN
                         * -------------------------------------------------
                         *
                         * triggerSOS() already placed the packet
                         * into the persistent DTN queue.
                         */
                        Log.d(
                            "ResQNetSOS",
                            "No immediate route. " +
                                    "SOS remains in DTN queue."
                        )

                        _sosState.value =
                            SosUiState.Queued(
                                packet.messageId
                            )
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
                            error.message
                                ?: "Unknown error"
                        )
                }
            )
        }
    }

    /**
     * Checks whether the backend has acknowledged
     * the SOS message.
     */
    fun checkAcknowledgement(
        messageId: String
    ) {

        viewModelScope.launch {

            try {

                val response =
                    ApiClient.apiService
                        .getAcknowledgement(
                            messageId
                        )

                if (
                    response.isSuccessful &&
                    response.body()
                        ?.acknowledged == true
                ) {

                    val body =
                        response.body()

                    _ackMessage.value =
                        "Rescue unit " +
                                "${body?.rescueUnitId ?: "assigned"} " +
                                "ETA " +
                                "${body?.etaMinutes ?: "unknown"} min"
                }

            } catch (exception: Exception) {

                Log.e(
                    "ResQNetSOS",
                    "Acknowledgement request failed",
                    exception
                )
            }
        }
    }

    sealed class SosUiState {

        object Idle :
            SosUiState()

        object Sending :
            SosUiState()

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