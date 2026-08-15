package com.resqnet.data

import com.resqnet.api.ApiClient
import com.resqnet.api.dto.DisasterContextRequest
import com.resqnet.api.dto.DisasterContextResponse

/**
 * Fetches environmental disaster context from FastAPI backend.
 * Future integration: DistilBERT risk scoring, GIS engines, remote sensing.
 */
interface DisasterContextService {
    suspend fun fetchContext(
        latitude: Double,
        longitude: Double,
        deviceId: String
    ): Result<DisasterContextResult>
}

data class DisasterContextResult(
    val riskScore: Float,
    val floodRisk: Float?,
    val landslideRisk: Float?,
    val satelliteMetadata: Map<String, Any>?
)

class DisasterContextServiceImpl(
    private val satelliteService: SatelliteImageService = SatelliteImageServiceStub()
) : DisasterContextService {

    override suspend fun fetchContext(
        latitude: Double,
        longitude: Double,
        deviceId: String
    ): Result<DisasterContextResult> {
        return try {
            val response = ApiClient.apiService.getDisasterContext(
                DisasterContextRequest(
                    latitude = latitude,
                    longitude = longitude,
                    deviceId = deviceId
                )
            )
            if (response.isSuccessful && response.body() != null) {
                val body: DisasterContextResponse = response.body()!!
                Result.success(
                    DisasterContextResult(
                        riskScore = body.riskScore,
                        floodRisk = body.floodRisk,
                        landslideRisk = body.landslideRisk,
                        satelliteMetadata = body.satelliteMetadata
                    )
                )
            } else {
                // Offline fallback: local stub + satellite placeholder
                val sat = satelliteService.requestImageryMetadata(latitude, longitude)
                Result.success(
                    DisasterContextResult(
                        riskScore = 0.5f,
                        floodRisk = null,
                        landslideRisk = null,
                        satelliteMetadata = sat.getOrNull()?.rawMetadata
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
