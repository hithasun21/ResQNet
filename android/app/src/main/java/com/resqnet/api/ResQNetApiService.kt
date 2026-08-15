package com.resqnet.api

import com.resqnet.api.dto.*
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API interface for FastAPI backend integration.
 * Endpoints align with React rescue dashboard (Leaflet + Chart.js).
 */
interface ResQNetApiService {

    @POST("sendSOS")
    suspend fun sendSOS(@Body request: SendSOSRequest): Response<SendSOSResponse>

    @POST("syncPackets")
    suspend fun syncPackets(@Body request: SyncPacketsRequest): Response<SendSOSResponse>

    @GET("getAcknowledgement")
    suspend fun getAcknowledgement(
        @Query("message_id") messageId: String
    ): Response<AcknowledgementResponse>

    @POST("uploadAnalytics")
    suspend fun uploadAnalytics(@Body request: AnalyticsUploadRequest): Response<SendSOSResponse>

    @POST("disaster/context")
    suspend fun getDisasterContext(@Body request: DisasterContextRequest): Response<DisasterContextResponse>
}
