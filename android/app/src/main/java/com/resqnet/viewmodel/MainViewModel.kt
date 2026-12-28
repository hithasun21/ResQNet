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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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

    private val activeSosMessageId =
        MutableStateFlow<String?>(null)

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            activeSosMessageId
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf(null)
                    } else {
                        app.sosRepository.observeSOSById(id)
                    }
                }
                .collect { entity ->
                    if (entity == null) return@collect
                    when (entity.transmissionStatus) {
                        "PENDING" -> {
                            _sosState.value = SosUiState.Queued(entity.messageId)
                        }
                        "SENT_MESH" -> {
                            _sosState.value = SosUiState.Relayed(entity.messageId)
                        }
                        "SENT_CLOUD", "ACKNOWLEDGED" -> {
                            _sosState.value = SosUiState.Delivered(entity.messageId)
                            if (entity.transmissionStatus == "ACKNOWLEDGED" && _ackMessage.value.isNullOrBlank()) {
                                _ackMessage.value = "Delivered to cloud (Gateway ACK)"
                            }
                        }
                        "FAILED" -> {
                            _sosState.value = SosUiState.Failed("SOS delivery failed or expired")
                        }
                    }
                }
        }
    }

    /**
     * Trigger a manual SOS.
     */
    fun triggerManualSOS(disasterType: String = "SOS") {

        viewModelScope.launch {

            _sosState.value =
                SosUiState.Sending

            Log.d(
                "ResQNet-SOS",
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
                        "ResQNet-SOS",
                        "SOS packet created: " +
                                packet.messageId
                    )

                    _ackMessage.value = null
                    activeSosMessageId.value = packet.messageId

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
                            "ResQNet-SOS",
                            "Internet available. " +
                                    "Sending directly to FastAPI."
                        )

                        val cloudSent =
                            app.sosRepository
                                .syncToCloud(packet)

                        if (cloudSent) {

                            _sosState.value =
                                SosUiState.Delivered(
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
                        "ResQNet-SOS",
                        "Trying Wi-Fi Direct mesh."
                    )

                    val meshSent =
                        try {

                            app.meshRepository
                                .broadcastSOS(packet)

                        } catch (exception: Exception) {

                            Log.e(
                                "ResQNet-SOS",
                                "Mesh transmission failed",
                                exception
                            )

                            false
                        }

                    if (meshSent) {

                        Log.d(
                            "ResQNet-SOS",
                            "SOS transmitted through mesh."
                        )

                        _sosState.value =
                            SosUiState.Relayed(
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
                            "ResQNet-SOS",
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
                        "ResQNet-SOS",
                        "Failed to create SOS packet",
                        error
                    )

                    activeSosMessageId.value = null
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
                    "ResQNet-SOS",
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

        data class Queued(
            val messageId: String
        ) : SosUiState()

        data class Relayed(
            val messageId: String
        ) : SosUiState()

        data class Delivered(
            val messageId: String
        ) : SosUiState()

        data class Failed(
            val error: String
        ) : SosUiState()
    }
}