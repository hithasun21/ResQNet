package com.resqnet.data

/**
 * Placeholder interface for future satellite imagery and remote sensing integration.
 * Backend will provide metadata via FastAPI; Android sends GPS coordinates.
 */
interface SatelliteImageService {
    suspend fun requestImageryMetadata(
        latitude: Double,
        longitude: Double,
        radiusKm: Float = 5f
    ): Result<SatelliteMetadata>
}

data class SatelliteMetadata(
    val source: String,
    val captureTimestamp: Long?,
    val resolutionMeters: Float?,
    val cloudCoverPercent: Float?,
    val rawMetadata: Map<String, Any> = emptyMap()
)

/** Default stub until backend satellite APIs are connected. */
class SatelliteImageServiceStub : SatelliteImageService {
    override suspend fun requestImageryMetadata(
        latitude: Double,
        longitude: Double,
        radiusKm: Float
    ): Result<SatelliteMetadata> = Result.success(
        SatelliteMetadata(
            source = "pending_backend_integration",
            captureTimestamp = null,
            resolutionMeters = null,
            cloudCoverPercent = null,
            rawMetadata = mapOf(
                "lat" to latitude,
                "lng" to longitude,
                "radius_km" to radiusKm,
                "status" to "awaiting_fastapi_satellite_endpoint"
            )
        )
    )
}
