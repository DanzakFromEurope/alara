package com.bettermyskoda.core.data

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Outside temperature for the car's parking position. The MySkoda public API does not
 * expose it (the official app shows "Exterior: 11°"), so it comes from Open-Meteo,
 * which needs no API key. Results are cached in memory for 15 minutes per position.
 */
class WeatherClient(
    private val client: OkHttpClient = OkHttpClient(),
    private val gson: Gson = Gson(),
) {

    private data class CacheEntry(val temperature: Double, val at: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun currentTemperatureCelsius(latitude: Double, longitude: Double): Double? =
        withContext(Dispatchers.IO) {
            val key = String.format(java.util.Locale.ROOT, "%.3f,%.3f", latitude, longitude)
            val now = System.currentTimeMillis()
            cache[key]?.takeIf { now - it.at < CACHE_MS }?.let { return@withContext it.temperature }
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude&current=temperature_2m"
            val temperature = try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = gson.fromJson(response.body?.string(), OpenMeteoResponse::class.java)
                    body?.current?.temperature
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (temperature != null) {
                cache[key] = CacheEntry(temperature, now)
            }
            temperature
        }

    private data class OpenMeteoResponse(val current: Current?)
    private data class Current(val temperature_2m: Double? = null) {
        val temperature: Double? get() = temperature_2m
    }

    private companion object {
        const val CACHE_MS = 15 * 60 * 1000L
    }
}
