package com.resqnet.data

/**
 * Integration hooks for future DistilBERT / scikit-learn / transformers backend APIs.
 * Android sends features; backend returns inference results.
 */
interface AiRiskClassifier {
    suspend fun classifyDisasterRisk(
        latitude: Double,
        longitude: Double,
        sensorFeatures: Map<String, Float>,
        voiceDetected: Boolean
    ): Result<Float>
}

interface AiVoiceAnalyzer {
    suspend fun analyzeAudioTranscript(transcript: String): Result<VoiceEmergencyResult>
}

data class VoiceEmergencyResult(
    val isEmergency: Boolean,
    val confidence: Float,
    val detectedPhrase: String?
)

/** Stub implementation until FastAPI ML endpoints are deployed. */
class AiRiskClassifierStub : AiRiskClassifier {
    override suspend fun classifyDisasterRisk(
        latitude: Double,
        longitude: Double,
        sensorFeatures: Map<String, Float>,
        voiceDetected: Boolean
    ): Result<Float> {
        var score = 0.3f
        if (voiceDetected) score += 0.4f
        sensorFeatures["acceleration"]?.let { if (it > 15f) score += 0.2f }
        return Result.success(score.coerceIn(0f, 1f))
    }
}

class AiVoiceAnalyzerStub : AiVoiceAnalyzer {
    private val emergencyPhrases = listOf(
        "help me", "save me", "emergency", "help", "sos"
    )

    override suspend fun analyzeAudioTranscript(transcript: String): Result<VoiceEmergencyResult> {
        val lower = transcript.lowercase()
        val match = emergencyPhrases.firstOrNull { lower.contains(it) }
        return Result.success(
            VoiceEmergencyResult(
                isEmergency = match != null,
                confidence = if (match != null) 0.85f else 0.1f,
                detectedPhrase = match
            )
        )
    }
}
