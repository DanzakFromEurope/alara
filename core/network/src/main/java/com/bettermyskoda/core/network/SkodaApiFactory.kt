package com.bettermyskoda.core.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Creates a [SkodaApi] bound to a single account API key. One instance per account;
 * the repository caches them. [baseUrl] defaults to the real API but can point at
 * the local mock (tools/mock-api) during development.
 */
class SkodaApiFactory(
    private val isDebug: Boolean = false,
) {

    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    fun create(apiKey: String, baseUrl: String = BASE_URL): SkodaApi {
        val clientBuilder = baseClient.newBuilder()
            .addInterceptor(ApiKeyInterceptor(apiKey))
        if (isDebug) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("X-API-Key")
            }
            clientBuilder.addInterceptor(logging)
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(clientBuilder.build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SkodaApi::class.java)
    }

    companion object {
        const val BASE_URL = "https://public.api.connect.skoda-auto.cz/"
    }
}
