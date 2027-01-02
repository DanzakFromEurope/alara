package com.alara.app.data

import android.content.Context
import com.alara.core.model.AppCurrency
import org.json.JSONObject

/**
 * Per-session cost record attached to a detected [com.alara.core.model.RefuelEvent].
 * Stores the local currency & unit price paid at the time of charging/refueling, plus the
 * frozen conversion rate to [homeCurrencyCode] captured when the session was saved.
 */
data class SessionCostEntry(
    val sessionKey: String,
    val pricePerUnit: Double,
    val currencyCode: String,
    val homeCurrencyCode: String,
    /** Multiplier converting 1 unit of [currencyCode] -> [homeCurrencyCode], frozen at save time. */
    val rateToHome: Double,
    /** Optional owner-entered exact kWh or litres billed (overrides % × capacity estimate). */
    val actualUnits: Double? = null,
    /** Optional manual override for whether cabin AC/preconditioning ran during this session. */
    val acWasActiveOverride: Boolean? = null,
    val note: String? = null,
) {
    val currency: AppCurrency get() = AppCurrency.fromCode(currencyCode)
    val homeCurrency: AppCurrency get() = AppCurrency.fromCode(homeCurrencyCode)
}

object SessionCostStore {
    private const val PREFS = "session_costs_v1"

    fun loadForVin(context: Context, vin: String): Map<String, SessionCostEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(vin, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val out = mutableMapOf<String, SessionCostEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.getJSONObject(k)
                out[k] = SessionCostEntry(
                    sessionKey = k,
                    pricePerUnit = obj.getDouble("pricePerUnit"),
                    currencyCode = obj.optString("currencyCode", AppCurrency.EUR.code),
                    homeCurrencyCode = obj.optString("homeCurrencyCode", AppCurrency.EUR.code),
                    rateToHome = obj.optDouble("rateToHome", 1.0),
                    actualUnits = obj.optDouble("actualUnits").takeIf { !it.isNaN() && it > 0.0 },
                    acWasActiveOverride = if (obj.has("acWasActiveOverride")) obj.optBoolean("acWasActiveOverride") else null,
                    note = obj.optString("note").takeIf { it.isNotBlank() },
                )
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun saveEntry(context: Context, vin: String, entry: SessionCostEntry): Map<String, SessionCostEntry> {
        val current = loadForVin(context, vin).toMutableMap()
        current[entry.sessionKey] = entry
        persist(context, vin, current)
        return current
    }

    /** Drops every saved cost entry for [vin] (used when removing demo data). */
    fun removeForVin(context: Context, vin: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(vin)
            .apply()
    }

    /**
     * Looks up a saved cost entry by exact [sessionKey] first, then falls back to any entry
     * with the same fuel/ev suffix whose timestamp falls near the session window (recovers
     * entries saved before start-time anchoring refinements).
     */
    fun findForEvent(
        entries: Map<String, SessionCostEntry>,
        sessionKey: String,
        startTs: Long,
        endTs: Long,
        isElectric: Boolean,
    ): SessionCostEntry? {
        entries[sessionKey]?.let { return it }
        val suffix = if (isElectric) "_ev" else "_fuel"
        val windowStart = startTs - 12L * 60 * 60 * 1000
        val windowEnd = endTs + 60L * 60 * 1000
        return entries.entries
            .asSequence()
            .filter { it.key.endsWith(suffix) }
            .mapNotNull { (k, v) ->
                val ts = k.substringBefore('_').toLongOrNull() ?: return@mapNotNull null
                if (ts in windowStart..windowEnd) kotlin.math.abs(ts - startTs) to v else null
            }
            .minByOrNull { it.first }
            ?.second
    }

    private fun persist(context: Context, vin: String, map: Map<String, SessionCostEntry>) {
        val root = JSONObject()
        map.forEach { (k, v) ->
            root.put(
                k,
                JSONObject().apply {
                    put("pricePerUnit", v.pricePerUnit)
                    put("currencyCode", v.currencyCode)
                    put("homeCurrencyCode", v.homeCurrencyCode)
                    put("rateToHome", v.rateToHome)
                    v.actualUnits?.let { put("actualUnits", it) }
                    v.acWasActiveOverride?.let { put("acWasActiveOverride", it) }
                    v.note?.let { put("note", it) }
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(vin, root.toString())
            .apply()
    }
}
