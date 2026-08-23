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
 * Singleton Retrofit client for cloud communication.
 *
 * The API base URL is read from SharedPreferences so that the
 * FastAPI backend URL can be changed from the Android Settings screen.
 */
object ApiClient {

    private const val PREFS_NAME = "resqnet_settings"
    private const val API_URL_KEY = "api_url"

    private lateinit var appContext: Context

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var retrofit: Retrofit? = null

    @Volatile
    private var service: ResQNetApiService? = null

    /**
     * Initializes the API client.
     * Called once from ResQNetApplication.onCreate().
     */
    fun initialize(context: Context) {
        appContext = context.applicationContext
        rebuildClient()
    }

    /**
     * Returns the current Retrofit API service.
     */
    val apiService: ResQNetApiService
        get() {
            check(::appContext.isInitialized) {
                "ApiClient has not been initialized. Call ApiClient.initialize(context) first."
            }

            return service ?: synchronized(this) {
                service ?: buildClient()
            }
        }

    /**
     * Rebuilds Retrofit using the latest URL saved in Settings.
     *
     * This is called after the user changes the FastAPI URL.
     */
    fun refresh() {
        check(::appContext.isInitialized) {
            "ApiClient has not been initialized. Call ApiClient.initialize(context) first."
        }

        synchronized(this) {
            rebuildClient()
        }
    }

    /**
     * Returns the currently configured API base URL.
     */
    fun getBaseUrl(): String {
        check(::appContext.isInitialized) {
            "ApiClient has not been initialized. Call ApiClient.initialize(context) first."
        }

        return getSavedBaseUrl()
    }

    private fun rebuildClient() {
        synchronized(this) {
            val newRetrofit = Retrofit.Builder()
                .baseUrl(getSavedBaseUrl())
                .client(okHttpClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()

            retrofit = newRetrofit
            service = newRetrofit.create(ResQNetApiService::class.java)
        }
    }

    private fun buildClient(): ResQNetApiService {
        val newRetrofit = Retrofit.Builder()
            .baseUrl(getSavedBaseUrl())
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        retrofit = newRetrofit

        return newRetrofit.create(ResQNetApiService::class.java).also {
            service = it
        }
    }

    private fun getSavedBaseUrl(): String {
        val prefs = appContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val savedUrl = prefs.getString(API_URL_KEY, null)

        val baseUrl = if (!savedUrl.isNullOrBlank()) {
            savedUrl.trim()
        } else {
            BuildConfig.API_BASE_URL
        }

        return normalizeBaseUrl(baseUrl)
    }

    private fun normalizeBaseUrl(url: String): String {
        return if (url.endsWith("/")) {
            url
        } else {
            "$url/"
        }
    }

    val moshiInstance: Moshi
        get() = moshi
}