package com.bettermyskoda.app.data

import android.content.Context
import com.bettermyskoda.core.model.AppCurrency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches and caches daily ECB exchange rates from the free, keyless Frankfurter API
 * (`https://api.frankfurter.app/latest?from=EUR`). Falls back to cached or built-in
 * rates when offline so travel cost logging always works.
 */
object ExchangeRateService {

    private const val PREFS = "exchange_rates_v1"
    private const val KEY_JSON = "eur_rates_json"
    private const val KEY_UPDATED_AT = "updated_at_ms"
    private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000

    /** Approximate fallback rates per 1 EUR when completely offline on first run. */
    private val fallbackPerEur: Map<String, Double> = mapOf(
        "EUR" to 1.0,
        "CZK" to 25.2,
        "GBP" to 0.84,
        "USD" to 1.08,
        "PLN" to 4.28,
        "CHF" to 0.94,
        "AUD" to 1.66,
        "NZD" to 1.82,
        "ZAR" to 19.6,
        "SEK" to 11.4,
        "NOK" to 11.7,
        "DKK" to 7.46,
        "HUF" to 405.0,
    )

    /**
     * Returns how many units of [to] equal 1 unit of [from] (e.g. `rate(EUR, CZK) ≈ 25.2`).
     * Refreshes from Frankfurter if the local cache is older than 24 hours.
     */
    suspend fun getRate(
        context: Context,
        from: AppCurrency,
        to: AppCurrency,
    ): Double = withContext(Dispatchers.IO) {
        if (from == to) return@withContext 1.0
        val rates = loadOrFetchEurRates(context)
        val fromPerEur = rates[from.code] ?: fallbackPerEur[from.code] ?: 1.0
        val toPerEur = rates[to.code] ?: fallbackPerEur[to.code] ?: 1.0
        toPerEur / fromPerEur
    }

    /** Synchronous lookup using cached or fallback rates (for instant UI display). */
    fun getCachedRate(
        context: Context,
        from: AppCurrency,
        to: AppCurrency,
    ): Double {
        if (from == to) return 1.0
        val rates = readCachedRates(context) ?: fallbackPerEur
        val fromPerEur = rates[from.code] ?: fallbackPerEur[from.code] ?: 1.0
        val toPerEur = rates[to.code] ?: fallbackPerEur[to.code] ?: 1.0
        return toPerEur / fromPerEur
    }

    private fun loadOrFetchEurRates(context: Context): Map<String, Double> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
        val cached = readCachedRates(context)
        if (cached != null && (System.currentTimeMillis() - updatedAt) < CACHE_TTL_MS) {
            return cached
        }
        val fetched = runCatching {
            val conn = (URL("https://api.frankfurter.app/latest?from=EUR").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val ratesObj = JSONObject(body).optJSONObject("rates")
                    if (ratesObj != null) {
                        val map = mutableMapOf("EUR" to 1.0)
                        val keys = ratesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            map[k] = ratesObj.optDouble(k, 1.0)
                        }
                        prefs.edit()
                            .putString(KEY_JSON, ratesObj.toString())
                            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
                            .apply()
                        map
                    } else null
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        return fetched ?: cached ?: fallbackPerEur
    }

    private fun readCachedRates(context: Context): Map<String, Double>? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_JSON, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf("EUR" to 1.0)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optDouble(k, 1.0)
            }
            map
        }.getOrNull()
    }
}
