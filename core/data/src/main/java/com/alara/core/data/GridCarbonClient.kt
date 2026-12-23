package com.alara.core.data

import com.alara.core.common.AppDispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Fetches live & historical European grid electricity carbon intensity (g CO₂/kWh)
 * from the free, keyless Fraunhofer ISE Energy-Charts public power API.
 */
class GridCarbonClient(
    private val dispatchers: AppDispatchers,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    // Cache by "country:hourBucket" so repeated UI renders don't re-fetch.
    private val cache = ConcurrentHashMap<String, Double>()

    /**
     * Returns generation-weighted grid CO₂ intensity in g CO₂/kWh for [countryCode]
     * over the window [startEpochMs..endEpochMs] (or the latest 2 hours if omitted).
     */
    suspend fun fetchGridCo2GPerKwh(
        countryCode: String,
        startEpochMs: Long? = null,
        endEpochMs: Long? = null,
    ): Double? = withContext(dispatchers.io) {
        val cc = countryCode.lowercase().ifBlank { "cz" }
        val nowSec = System.currentTimeMillis() / 1000L
        val endSec = (endEpochMs?.div(1000L)) ?: nowSec
        val startSec = (startEpochMs?.div(1000L))?.coerceAtMost(endSec - 900L) ?: (endSec - 7200L)
        val bucket = "$cc:${startSec / 3600L}:${endSec / 3600L}"
        cache[bucket]?.let { return@withContext it }

        val url = "https://api.energy-charts.info/public_power?country=$cc&start=$startSec&end=$endSec"
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Alara-Android/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                parseWeightedCo2(body)?.also { cache[bucket] = it }
            }
        }.getOrNull()
    }

    private fun parseWeightedCo2(json: String): Double? {
        val root = JSONObject(json)
        val types = root.optJSONArray("production_types") ?: return null
        var totalMw = 0.0
        var weightedCo2 = 0.0
        for (i in 0 until types.length()) {
            val item = types.optJSONObject(i) ?: continue
            val name = item.optString("name", "").lowercase()
            val factor = emissionFactorGPerKwh(name) ?: continue
            val data = item.optJSONArray("data") ?: continue
            var sum = 0.0
            var count = 0
            for (j in 0 until data.length()) {
                if (!data.isNull(j)) {
                    val v = data.optDouble(j, Double.NaN)
                    if (!v.isNaN() && v > 0.0) {
                        sum += v
                        count++
                    }
                }
            }
            if (count > 0) {
                val avgMw = sum / count
                totalMw += avgMw
                weightedCo2 += avgMw * factor
            }
        }
        return if (totalMw > 1.0) weightedCo2 / totalMw else null
    }

    /** Standard IPCC median lifecycle emission factors (g CO₂eq/kWh) per Energy-Charts source. */
    private fun emissionFactorGPerKwh(sourceNameLower: String): Double? = when {
        "load" in sourceNameLower || "cross border" in sourceNameLower || "residual" in sourceNameLower -> null
        "pumped storage" in sourceNameLower && "consumption" in sourceNameLower -> null
        "brown coal" in sourceNameLower || "lignite" in sourceNameLower -> 1050.0
        "hard coal" in sourceNameLower -> 820.0
        "oil" in sourceNameLower -> 650.0
        "fossil gas" in sourceNameLower || "natural gas" in sourceNameLower -> 490.0
        "waste" in sourceNameLower -> 350.0
        "biomass" in sourceNameLower -> 230.0
        "geothermal" in sourceNameLower -> 38.0
        "solar" in sourceNameLower -> 41.0
        "hydro" in sourceNameLower -> 24.0
        "wind" in sourceNameLower -> 12.0
        "nuclear" in sourceNameLower -> 12.0
        "others" in sourceNameLower || "other" in sourceNameLower -> 300.0
        else -> null
    }
}
