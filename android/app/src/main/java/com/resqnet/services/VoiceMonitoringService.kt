package com.resqnet.services

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.resqnet.ResQNetApplication
import com.resqnet.data.AiVoiceAnalyzerStub
import com.resqnet.database.entities.VoiceTriggerEventEntity
import kotlinx.coroutines.*

/**
 * Background voice monitoring for emergency phrase detection.
 * Uses Android SpeechRecognizer with offline-capable intent where available.
 */
class VoiceMonitoringService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val voiceAnalyzer = AiVoiceAnalyzerStub()
    private lateinit var app: ResQNetApplication

    private val emergencyPhrases = listOf("help me", "save me", "emergency", "help", "sos")

    override fun onCreate() {
        super.onCreate()
        app = ResQNetApplication.get(application)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            initSpeechRecognizer()
        }
    }

    private fun initSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { restartListening() }
                override fun onError(error: Int) { restartListening() }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull() ?: return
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
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Prefer on-device recognition when available (Android 12+)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun restartListening() {
        scope.launch {
            delay(500)
            try { speechRecognizer?.startListening(createListenIntent()) } catch (_: Exception) { }
        }
    }

    private fun createListenIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    private suspend fun checkPartialPhrase(text: String) {
        val lower = text.lowercase()
        if (emergencyPhrases.any { lower.contains(it) }) {
            processTranscript(text)
        }
    }

    private suspend fun processTranscript(text: String) {
        val result = voiceAnalyzer.analyzeAudioTranscript(text)
        result.getOrNull()?.let { analysis ->
            app.database.voiceTriggerDao().insert(
                VoiceTriggerEventEntity(
                    detectedPhrase = analysis.detectedPhrase ?: text,
                    confidence = analysis.confidence,
                    triggeredSosId = null
                )
            )
            if (analysis.isEmergency) {
                val sosResult = app.sosRepository.triggerSOS(voiceDetected = true, silentMode = true)
                sosResult.getOrNull()?.let { packet ->
                    app.meshRepository.broadcastSOS(packet)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (speechRecognizer == null) initSpeechRecognizer()
        return START_STICKY
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
