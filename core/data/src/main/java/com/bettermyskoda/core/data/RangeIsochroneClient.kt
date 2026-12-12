package com.bettermyskoda.core.data

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** One geographic coordinate in a road-network range polygon. */
data class RangePoint(val latitude: Double, val longitude: Double)

/** Road-aware reachability polygons returned by Valhalla (or empty if unavailable). */
data class RangePolygons(
    /** Outer polygon: up to 100% of current range (capped to API limit). */
    val oneWay: List<RangePoint>,
    /** Inner polygon: up to 50% of current range (safe round-trip). */
    val roundTrip: List<RangePoint>,
    /** Actual km represented by [oneWay] (may be capped below total range). */
    val oneWayKm: Double,
    /** Actual km represented by [roundTrip]. */
    val roundTripKm: Double,
    /** True when computed from the road network, false when geometric fallback. */
    val isRoadAware: Boolean,
)

/**
 * Fetches road-network isodistance polygons from OpenStreetMap's public Valhalla service
 * (no API key required). Results are cached in memory per (lat, lon, rangeKm).
 */
class RangeIsochroneClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build(),
) {

    private data class CacheEntry(val polygons: RangePolygons, val at: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun fetchRangePolygons(
        latitude: Double,
        longitude: Double,
        totalRangeKm: Double,
    ): RangePolygons? = withContext(Dispatchers.IO) {
        if (totalRangeKm < 2.0) return@withContext null

        val oneWayKm = totalRangeKm.coerceAtMost(MAX_VALHALLA_KM)
        val roundTripKm = (totalRangeKm * 0.5).coerceAtMost(MAX_VALHALLA_KM)
        val key = String.format(Locale.ROOT, "%.3f,%.3f,%.0f", latitude, longitude, oneWayKm)
        val now = System.currentTimeMillis()
        cache[key]?.takeIf { now - it.at < CACHE_MS }?.let { return@withContext it.polygons }

        val contoursJson = if (roundTripKm >= 2.0 && oneWayKm - roundTripKm >= 2.0) {
            """[{"distance":${"%.1f".format(Locale.ROOT, roundTripKm)}},{"distance":${"%.1f".format(Locale.ROOT, oneWayKm)}}]"""
        } else {
            """[{"distance":${"%.1f".format(Locale.ROOT, oneWayKm)}}]"""
        }
        val payload = """{"locations":[{"lat":$latitude,"lon":$longitude}],"costing":"auto","contours":$contoursJson,"polygons":true,"generalize":400}"""

        val result = try {
            val request = Request.Builder()
                .url(VALHALLA_URL)
                .header("User-Agent", "OurSkoda-Android/1.0")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                parseValhallaGeoJson(body, oneWayKm, roundTripKm)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        if (result != null) {
            cache[key] = CacheEntry(result, now)
        }
        result
    }

    private fun parseValhallaGeoJson(
        body: String,
        oneWayKm: Double,
        roundTripKm: Double,
    ): RangePolygons? {
        val root = JsonParser.parseString(body).asJsonObject
        val features = root.getAsJsonArray("features") ?: return null
        if (features.size() == 0) return null

        // Valhalla returns features ordered from largest contour to smallest.
        val rings = mutableListOf<Pair<Double, List<RangePoint>>>()
        for (i in 0 until features.size()) {
            val feature = features[i].asJsonObject
            val contourKm = feature.getAsJsonObject("properties")?.get("contour")?.asDouble ?: 0.0
            val geom = feature.getAsJsonObject("geometry") ?: continue
            val type = geom.get("type")?.asString
            val coordsArray = geom.getAsJsonArray("coordinates") ?: continue
            val outerRing = when (type) {
                "Polygon" -> coordsArray.get(0)?.asJsonArray
                "MultiPolygon" -> coordsArray.get(0)?.asJsonArray?.get(0)?.asJsonArray
                else -> null
            } ?: continue
            val points = downsampleRing(outerRing, maxPoints = 180)
            if (points.size >= 3) {
                rings += contourKm to points
            }
        }
        if (rings.isEmpty()) return null
        rings.sortByDescending { it.first }

        val outer = rings.first().second
        val inner = if (rings.size >= 2) rings.last().second else emptyList()
        return RangePolygons(
            oneWay = outer,
            roundTrip = inner,
            oneWayKm = rings.first().first.takeIf { it > 0 } ?: oneWayKm,
            roundTripKm = if (rings.size >= 2) rings.last().first else roundTripKm,
            isRoadAware = true,
        )
    }

    private fun downsampleRing(ring: com.google.gson.JsonArray, maxPoints: Int): List<RangePoint> {
        val total = ring.size()
        if (total == 0) return emptyList()
        val step = max(1, total / maxPoints)
        val out = ArrayList<RangePoint>(minOf(total, maxPoints + 2))
        var i = 0
        while (i < total) {
            val pair = ring[i].asJsonArray
            if (pair.size() >= 2) {
                // GeoJSON is [lon, lat].
                out += RangePoint(latitude = pair[1].asDouble, longitude = pair[0].asDouble)
            }
            i += step
        }
        return out
    }

    private companion object {
        const val VALHALLA_URL = "https://valhalla1.openstreetmap.de/isochrone"
        const val MAX_VALHALLA_KM = 200.0
        const val CACHE_MS = 15 * 60 * 1000L
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
