package com.alara.core.storage

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A named charge-limit preset: one-tap target SoC with a user-visible name. */
data class ChargeLimitPreset(
    val id: String,
    val name: String,
    val targetPercent: Int,
)

/** The built-in presets every car starts with. */
fun defaultPresets(): List<ChargeLimitPreset> = listOf(
    ChargeLimitPreset(id = "daily", name = "Daily", targetPercent = 80),
    ChargeLimitPreset(id = "trip", name = "Trip", targetPercent = 100),
    ChargeLimitPreset(id = "storage", name = "Storage", targetPercent = 60),
)

/**
 * Virtual charge limit for one VIN: cars that can stop charging but have no native
 * `setChargingLimit` operation (e.g. the Škoda CitigoE iV) get polled by the sync
 * worker while charging and are sent `StopCharging` once [targetPercent] is reached.
 *
 * Also backs the unified Charge Limit UI for native-limit cars: [presets],
 * [activePresetId] and [defaultPresetId] are shared so both car kinds offer the same
 * named one-tap presets.
 */
data class VirtualChargeLimitConfig(
    val enabled: Boolean = false,
    val targetPercent: Int = 80,
    /** Last time the worker sent StopCharging for this VIN; debounces repeat stops. */
    val lastStoppedAtEpochMs: Long = 0L,
    val presets: List<ChargeLimitPreset> = defaultPresets(),
    val activePresetId: String? = "daily",
    val defaultPresetId: String = "daily",
)

/** Per-VIN [VirtualChargeLimitConfig] persistence, keyed by VIN inside one prefs file. */
object VirtualChargeLimitStore {
    private const val PREFS_NAME = "virtual_charge_limit_v1"
    /** Sentinel stored in prefs when activePresetId is explicitly null (key removed otherwise). */
    private const val NULL_SENTINEL = "__null__"

    fun load(context: Context, vin: String): VirtualChargeLimitConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val presetsJson = prefs.getString("presets_$vin", null)
        val presets = presetsJson?.let { parsePresets(it) } ?: defaultPresets()
        // Distinguish "key absent" (legacy install, default to "daily") from "explicitly null"
        // (user deleted the active preset). putString(key, null) removes the key, so we store
        // a sentinel for explicit null.
        val activePresetId = when {
            prefs.getString("active_preset_$vin", null) == NULL_SENTINEL -> null
            prefs.contains("active_preset_$vin") -> prefs.getString("active_preset_$vin", null)
            else -> "daily"
        }
        return VirtualChargeLimitConfig(
            enabled = prefs.getBoolean("enabled_$vin", false),
            targetPercent = prefs.getInt("target_$vin", 80),
            lastStoppedAtEpochMs = prefs.getLong("stopped_at_$vin", 0L),
            presets = presets,
            activePresetId = activePresetId,
            defaultPresetId = prefs.getString("default_preset_$vin", null) ?: "daily",
        )
    }

    fun save(context: Context, vin: String, config: VirtualChargeLimitConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled_$vin", config.enabled)
            .putInt("target_$vin", config.targetPercent)
            .putLong("stopped_at_$vin", config.lastStoppedAtEpochMs)
            .putString("presets_$vin", presetsToJson(config.presets))
            .putString("active_preset_$vin", config.activePresetId ?: NULL_SENTINEL)
            .putString("default_preset_$vin", config.defaultPresetId)
            .apply()
    }

    /** Records that the worker just sent StopCharging for this VIN (starts the debounce window). */
    fun markStopped(context: Context, vin: String, nowMs: Long = System.currentTimeMillis()) {
        save(context, vin, load(context, vin).copy(lastStoppedAtEpochMs = nowMs))
    }

    private fun presetsToJson(presets: List<ChargeLimitPreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("targetPercent", preset.targetPercent)
                },
            )
        }
        return array.toString()
    }

    private fun parsePresets(json: String): List<ChargeLimitPreset>? {
        return runCatching {
            val array = JSONArray(json)
            val out = mutableListOf<ChargeLimitPreset>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                out += ChargeLimitPreset(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    targetPercent = obj.getInt("targetPercent"),
                )
            }
            out.ifEmpty { null }
        }.getOrNull()
    }
}
