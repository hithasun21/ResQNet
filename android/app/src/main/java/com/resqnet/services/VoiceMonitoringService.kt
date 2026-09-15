package com.resqnet.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.resqnet.R
import com.resqnet.ResQNetApplication
import com.resqnet.data.AiVoiceAnalyzerStub
import com.resqnet.database.entities.VoiceTriggerEventEntity
import com.resqnet.ui.main.MainActivity
import kotlinx.coroutines.*

/**
 * Foreground service for continuous emergency voice phrase monitoring.
 *
 * Architecture:
 *   Android SpeechRecognizer
 *     → transcript
 *     → AiVoiceAnalyzerStub (heuristic substring emergency-phrase classifier)
 *     → candidate-window / confirmation logic (with cooldown)
 *     → SOSRepository.triggerSOS(voiceDetected = true)     [real GPS required]
 *     → Internet cloud sync OR Wi-Fi Direct mesh broadcast OR DTN queue
 *
 * This service does NOT bypass the SOS pipeline.
 * SOS creation fails cleanly if GPS is unavailable (no fake coordinates).
 *
 * NOTE: AiVoiceAnalyzerStub performs heuristic substring matching.
 * It is NOT a trained ML model. Outputs labelled accordingly.
 */
class VoiceMonitoringService : Service() {

    // -------------------------------------------------------------------------
    // Dependencies
    // -------------------------------------------------------------------------
    private var speechRecognizer: SpeechRecognizer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val voiceAnalyzer = AiVoiceAnalyzerStub()
    private lateinit var app: ResQNetApplication

    // -------------------------------------------------------------------------
    // Candidate-window / cooldown state
    // (Mirrors the constants in MainViewModel.companion for consistency)
    // -------------------------------------------------------------------------
    private var voiceCooldownMs: Long = 0L
    private var candidateWindowStartMs: Long = 0L

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    override fun onCreate() {
        super.onCreate()
        app = ResQNetApplication.get(application)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()

        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            if (speechRecognizer == null) {
                initSpeechRecognizer()
            }
        } else {
            Log.w(TAG, "SpeechRecognizer not available on this device/ROM — voice monitoring inactive")
            updateNotification("Voice monitoring unavailable on this device")
        }

        return START_STICKY
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // -------------------------------------------------------------------------
    // Foreground notification
    // -------------------------------------------------------------------------

    private fun startAsForeground() {
        val notification = buildNotification("Listening for voice emergency…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(android.app.NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ResQNet Voice SOS")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    // -------------------------------------------------------------------------
    // SpeechRecognizer
    // -------------------------------------------------------------------------

    private fun initSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    restartListening()
                }

                override fun onError(error: Int) {
                    Log.d(TAG, "SpeechRecognizer error code: $error — restarting")
                    restartListening()
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull() ?: return
                    Log.d(TAG, "SpeechRecognizer result: \"$text\"")
                    scope.launch { processTranscript(text) }
                    restartListening()
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    matches?.firstOrNull()?.let { text ->
                        scope.launch { checkPartialPhrase(text) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        startListening()
        Log.d(TAG, "SpeechRecognizer initialized")
    }

    private fun startListening() {
        speechRecognizer?.startListening(createListenIntent())
    }

    private fun restartListening() {
        scope.launch {
            delay(500)
            try {
                speechRecognizer?.startListening(createListenIntent())
            } catch (_: Exception) {}
        }
    }

    private fun createListenIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        // Request on-device recognition (Android 12+; falls back to online gracefully)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    // -------------------------------------------------------------------------
    // Partial-result quick scan (gate before full analysis)
    // -------------------------------------------------------------------------

    private suspend fun checkPartialPhrase(text: String) {
        val lower = text.lowercase()
        if (QUICK_SCAN_PHRASES.any { lower.contains(it) }) {
            processTranscript(text)
        }
    }

    // -------------------------------------------------------------------------
    // Transcript → classification → candidate window → SOS dispatch
    // -------------------------------------------------------------------------

    private suspend fun processTranscript(text: String) {
        // Step 1: heuristic emergency-phrase classification (AiVoiceAnalyzerStub)
        // NOTE: This is substring matching, NOT a trained ML model.
        val analysisResult = voiceAnalyzer.analyzeAudioTranscript(text)
        val analysis = analysisResult.getOrNull() ?: return

        if (!analysis.isEmergency) {
            Log.d(TAG, "Transcript \"$text\" — no emergency phrase detected")
            return
        }

        Log.d(TAG, "Emergency phrase detected: \"${analysis.detectedPhrase}\" (heuristic confidence: ${analysis.confidence})")

        // Step 2: log the detection to Room DB regardless of whether SOS is confirmed
        try {
            app.database.voiceTriggerDao().insert(
                VoiceTriggerEventEntity(
                    detectedPhrase = analysis.detectedPhrase ?: text,
                    confidence = analysis.confidence,
                    triggeredSosId = null
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to log voice trigger event", e)
        }

        // Step 3: cooldown check — suppress repeated triggers within COOLDOWN_MS
        val now = System.currentTimeMillis()
        if (now - voiceCooldownMs < COOLDOWN_MS) {
            Log.d(TAG, "Voice SOS suppressed — still in cooldown (${COOLDOWN_MS / 1000}s)")
            updateNotification("Voice SOS cooldown active")
            return
        }

        // Step 4: candidate-window confirmation
        // First detection → open candidate window and wait for a second detection
        // Second detection within CONFIRMATION_WINDOW_MS → confirmed → dispatch SOS
        if (now - candidateWindowStartMs > CONFIRMATION_WINDOW_MS) {
            // No active window yet — open one and wait for confirmation
            candidateWindowStartMs = now
            Log.d(TAG, "Voice SOS candidate opened — awaiting confirmation within ${CONFIRMATION_WINDOW_MS / 1000}s")
            updateNotification("Emergency phrase heard — say it again to confirm SOS")
            return
        }

        // Within confirmation window — this is the confirming detection
        Log.d(TAG, "Voice SOS CONFIRMED — dispatching SOS")
        updateNotification("Voice SOS confirmed — sending emergency alert")

        // Step 5: enter cooldown to prevent duplicate SOS storms
        voiceCooldownMs = now
        candidateWindowStartMs = 0L

        // Step 6: dispatch through the existing SOS pipeline
        // Internet-first → Mesh → DTN (mirrors MainViewModel.triggerManualSOS)
        dispatchVoiceSOS(analysis.detectedPhrase ?: text)
    }

    /**
     * Creates and dispatches a voice-detected SOS through the same pipeline
     * used by manual SOS:
     *   1. SOSRepository.triggerSOS() — requires real GPS, creates MeshPacket, enqueues DTN
     *   2. Internet-first cloud sync if available
     *   3. Wi-Fi Direct mesh broadcast as fallback
     *   4. Packet remains in DTN queue if both fail
     *
     * GPS failure results in a clean error log — no fabricated coordinates.
     */
    private fun dispatchVoiceSOS(detectedPhrase: String) {
        scope.launch {
            val result = app.sosRepository.triggerSOS(
                voiceDetected = true,
                silentMode = true,   // Background service — no UI confirmation dialog
                disasterType = "SOS"
            )

            result.fold(
                onSuccess = { packet ->
                    Log.d(TAG, "Voice SOS packet created: ${packet.messageId}")

                    // Update the log entry with the triggered SOS message ID
                    try {
                        app.database.voiceTriggerDao().updateTriggeredSosId(
                            detectedPhrase, packet.messageId
                        )
                    } catch (_: Exception) {}

                    // Internet-first — direct cloud sync if gateway
                    if (app.connectivityMonitor.hasInternet.value) {
                        val cloudSent = app.sosRepository.syncToCloud(packet)
                        if (cloudSent) {
                            Log.d(TAG, "Voice SOS sent to cloud successfully")
                            updateNotification("Voice SOS sent — rescue alerted")
                            return@fold
                        }
                    }

                    // Mesh broadcast fallback
                    val meshSent = try {
                        app.meshRepository.broadcastSOS(packet)
                    } catch (e: Exception) {
                        Log.e(TAG, "Voice SOS mesh broadcast failed", e)
                        false
                    }

                    if (meshSent) {
                        Log.d(TAG, "Voice SOS transmitted through Wi-Fi Direct mesh")
                        updateNotification("Voice SOS relayed via mesh network")
                    } else {
                        // DTN queue — packet already persisted by triggerSOS(); will retry
                        Log.d(TAG, "Voice SOS queued in DTN — will retry when route available")
                        updateNotification("Voice SOS queued — will retry automatically")
                    }
                },
                onFailure = { error ->
                    // GPS unavailable or repository failure — fail cleanly, no fake coordinates
                    Log.e(TAG, "Voice SOS failed: ${error.message}")
                    updateNotification("Voice SOS failed: ${error.message?.take(60)}")
                    // Reset confirmation window so a second attempt can be made
                    candidateWindowStartMs = 0L
                    voiceCooldownMs = 0L
                }
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "resqnet_voice"
        const val NOTIFICATION_ID = 1002
        private const val TAG = "ResQNetVoice"

        // Mirrors MainViewModel.companion — keep in sync if changed
        private const val COOLDOWN_MS = 10_000L
        private const val CONFIRMATION_WINDOW_MS = 5_000L

        // Quick-scan phrases for partial results (avoids full analysis on every word)
        private val QUICK_SCAN_PHRASES = listOf(
            "help", "help me", "save me", "emergency", "sos"
        )
    }
}


