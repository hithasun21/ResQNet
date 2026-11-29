package com.resqnet.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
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
                            "ResQNetSOS",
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

    sealed class VoiceSoSState {
        data object Idle : VoiceSoSState()
        data object RequestingPermission : VoiceSoSState()
        data class PermissionDenied(val permanent: Boolean) : VoiceSoSState()
        data object Listening : VoiceSoSState()
        data object Candidate : VoiceSoSState()
        data object Cooldown : VoiceSoSState()
        data class Error(val message: String) : VoiceSoSState()
    }

    interface VoiceEventListener {
        fun onVoiceSoSStateUpdated(state: VoiceSoSState) {}
        fun onVoiceSoSChangeListenerOff() {}
        fun onVoiceSoSConfirmed() {}
    }

    private val voiceEventListenerList = mutableListOf<VoiceEventListener>()

    fun addVoiceEventListener(listener: VoiceEventListener) {
        voiceEventListenerList.add(listener)
    }

    fun removeVoiceEventListener(listener: VoiceEventListener) {
        voiceEventListenerList.remove(listener)
    }

    private val _voiceSoSState = MutableStateFlow<VoiceSoSState>(VoiceSoSState.Idle)
    val voiceSoSState: StateFlow<VoiceSoSState> = _voiceSoSState

    private val _voiceSOSStatus = MutableStateFlow("")
    val voiceSOSStatus: StateFlow<String> = _voiceSOSStatus

    private var voiceCooldownMs: Long = 0L
    private var candidateWindowStartMs: Long = 0L

    suspend fun updateVoiceSoSState(state: VoiceSoSState) {
        _voiceSoSState.value = state
    }

    fun requestVoiceSoSEnable(context: Context) {
        viewModelScope.launch {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                updateVoiceSoSState(VoiceSoSState.Listening)
                voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.Listening) }
                return@launch
            }
            updateVoiceSoSState(VoiceSoSState.RequestingPermission)
            voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.RequestingPermission) }
        }
    }

    fun notifyVoiceSoSPermissionGranted() {
        viewModelScope.launch {
            updateVoiceSoSState(VoiceSoSState.Listening)
            voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.Listening) }
        }
    }

    fun notifyVoiceSoSPermissionDenied(permanent: Boolean) {
        viewModelScope.launch {
            updateVoiceSoSState(VoiceSoSState.PermissionDenied(permanent))
            voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.PermissionDenied(permanent)) }
        }
    }

    fun setVoiceSoSUnavailable(errorMessage: String) {
        viewModelScope.launch {
            updateVoiceSoSState(VoiceSoSState.Error(errorMessage))
            voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.Error(errorMessage)) }
        }
    }

    fun stopVoiceSoS() {
        viewModelScope.launch {
            voiceEventListenerList.forEach { it.onVoiceSoSChangeListenerOff() }
            updateVoiceSoSState(VoiceSoSState.Idle)
        }
    }

    fun voiceRecognitionCandidate(phrase: String) {
        viewModelScope.launch {
            if (System.currentTimeMillis() - voiceCooldownMs < COOLDOWN_MS) {
                updateVoiceSoSStatus("Voice SOS cooldown active.")
                return@launch
            }
            val normalized = normalizePhrase(phrase)
            if (!VALID_PHRASES.any { normalized.contains(it, ignoreCase = true) }) {
                return@launch
            }
            val now = System.currentTimeMillis()
            if (now - candidateWindowStartMs <= CONFIRMATION_WINDOW_MS) {
                voiceEventListenerList.forEach { it.onVoiceSoSConfirmed() }
                updateVoiceSoSStatus("Voice SOS confirmed. Sending SOS...")
            } else {
                candidateWindowStartMs = now
                updateVoiceSoSStatus("HELP candidate heard. Waiting for confirmation...")
                updateVoiceSoSState(VoiceSoSState.Candidate)
            }
        }
    }

    fun resetVoiceSoSConfirmation() {
        viewModelScope.launch {
            updateVoiceSoSState(VoiceSoSState.Listening)
        }
    }

    fun enterVoiceSoSCooldown() {
        viewModelScope.launch {
            voiceCooldownMs = System.currentTimeMillis()
            updateVoiceSoSState(VoiceSoSState.Cooldown)
            voiceEventListenerList.forEach { it.onVoiceSoSStateUpdated(VoiceSoSState.Cooldown) }
        }
    }

    private fun normalizePhrase(phrase: String): String {
        return phrase.trim().replace("\\s+".toRegex(), " ")
    }

    suspend fun getVoiceSoSStatus(): String = _voiceSOSStatus.value

    fun setVoiceSoSStatus(message: String) {
        _voiceSOSStatus.value = message
    }

    private fun updateVoiceSoSStatus(message: String) {
        _voiceSOSStatus.value = message
    }

    companion object {
        private const val COOLDOWN_MS = 10_000L
        private const val CONFIRMATION_WINDOW_MS = 5_000L
        private val VALID_PHRASES = listOf("help", "help me", "save me", "emergency", "sos")
    }
}