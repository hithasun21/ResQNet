package com.resqnet.api

import android.content.Context
import com.resqnet.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Singleton Retrofit client used for communication
 * between the Android application and the FastAPI backend.
 *
 * The API URL can be changed from application settings.
 */
object ApiClient {

    private const val PREFS_NAME = "resqnet_settings"
    private const val API_URL_KEY = "api_url"

    private lateinit var appContext: Context

    private val moshi: Moshi =
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

    private val okHttpClient: OkHttpClient by lazy {

        val logging =
            HttpLoggingInterceptor().apply {

                level =
                    if (BuildConfig.DEBUG) {
                        HttpLoggingInterceptor.Level.BODY
                    } else {
                        HttpLoggingInterceptor.Level.NONE
                    }
            }

        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(
                30,
                TimeUnit.SECONDS
            )
            .readTimeout(
                30,
                TimeUnit.SECONDS
            )
            .writeTimeout(
                30,
                TimeUnit.SECONDS
            )
            .build()
    }

    @Volatile
    private var service: ResQNetApiService? = null

    /**
     * Initialize the API client.
     *
     * Called once from ResQNetApplication.onCreate().
     */
    fun initialize(context: Context) {

        appContext =
            context.applicationContext

        synchronized(this) {
            rebuildClient()
        }
    }

    /**
     * Current Retrofit API service.
     */
    val apiService: ResQNetApiService
        get() {

            check(::appContext.isInitialized) {
                "ApiClient has not been initialized. " +
                        "Call ApiClient.initialize(context) first."
            }

            return service
                ?: synchronized(this) {
                    service
                        ?: buildClient()
                }
        }

    /**
     * Rebuild Retrofit after the API URL changes.
     */
    fun refresh() {

        check(::appContext.isInitialized) {
            "ApiClient has not been initialized."
        }

        synchronized(this) {
            rebuildClient()
        }
    }

    /**
     * Returns the currently configured base URL.
     */
    fun getBaseUrl(): String {

        check(::appContext.isInitialized) {
            "ApiClient has not been initialized."
        }

        return getSavedBaseUrl()
    }

    private fun rebuildClient() {

        val retrofit =
            Retrofit.Builder()
                .baseUrl(getSavedBaseUrl())
                .client(okHttpClient)
                .addConverterFactory(
                    MoshiConverterFactory.create(moshi)
                )
                .build()

        service =
            retrofit.create(
                ResQNetApiService::class.java
            )
    }

    private fun buildClient(): ResQNetApiService {

        val retrofit =
            Retrofit.Builder()
                .baseUrl(getSavedBaseUrl())
                .client(okHttpClient)
                .addConverterFactory(
                    MoshiConverterFactory.create(moshi)
                )
                .build()

        return retrofit
            .create(ResQNetApiService::class.java)
            .also {
                service = it
            }
    }

    private fun getSavedBaseUrl(): String {

        val prefs =
            appContext.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )

        val savedUrl =
            prefs.getString(
                API_URL_KEY,
                null
            )

        val baseUrl =
            if (!savedUrl.isNullOrBlank()) {
                savedUrl.trim()
            } else {
                BuildConfig.API_BASE_URL.trim()
            }

        return normalizeBaseUrl(baseUrl)
    }

    private fun normalizeBaseUrl(
        url: String
    ): String {

        return if (url.endsWith("/")) {
            url
        } else {
            "$url/"
        }
    }

    /**
     * Exposes the Moshi instance to components
     * that need local JSON serialization.
     */
    val moshiInstance: Moshi
        get() = moshi
}