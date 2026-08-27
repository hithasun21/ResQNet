package com.resqnet.api

import com.resqnet.api.dto.AcknowledgementResponse
import com.resqnet.api.dto.AnalyticsUploadRequest
import com.resqnet.api.dto.DisasterContextRequest
import com.resqnet.api.dto.DisasterContextResponse
import com.resqnet.api.dto.SendSOSRequest
import com.resqnet.api.dto.SendSOSResponse
import com.resqnet.api.dto.SyncPacketsRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Retrofit API interface for the ResQNet FastAPI backend.
 */
interface ResQNetApiService {

    @POST("sos")
    suspend fun sendSOS(
        @Body request: SendSOSRequest
    ): Response<SendSOSResponse>

    @POST("syncPackets")
    suspend fun syncPackets(
        @Body request: SyncPacketsRequest
    ): Response<SendSOSResponse>

    @GET("getAcknowledgement")
    suspend fun getAcknowledgement(
        @Query("message_id") messageId: String
    ): Response<AcknowledgementResponse>

    @POST("uploadAnalytics")
    suspend fun uploadAnalytics(
        @Body request: AnalyticsUploadRequest
    ): Response<SendSOSResponse>

    @POST("disaster/context")
    suspend fun getDisasterContext(
        @Body request: DisasterContextRequest
    ): Response<DisasterContextResponse>
}