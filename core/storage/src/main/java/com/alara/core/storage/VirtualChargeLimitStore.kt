package com.alara.core.storage

import android.content.Context

/**
 * Virtual charge limit for one VIN: cars that can stop charging but have no native
 * `setChargingLimit` operation (e.g. the Škoda CitigoE iV) get polled by the sync
 * worker while charging and are sent `StopCharging` once [targetPercent] is reached.
 */
data class VirtualChargeLimitConfig(
    val enabled: Boolean = false,
    val targetPercent: Int = 80,
    /** Last time the worker sent StopCharging for this VIN; debounces repeat stops. */
    val lastStoppedAtEpochMs: Long = 0L,
)

/** Per-VIN [VirtualChargeLimitConfig] persistence, keyed by VIN inside one prefs file. */
object VirtualChargeLimitStore {
    private const val PREFS_NAME = "virtual_charge_limit_v1"

    fun load(context: Context, vin: String): VirtualChargeLimitConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VirtualChargeLimitConfig(
            enabled = prefs.getBoolean("enabled_$vin", false),
            targetPercent = prefs.getInt("target_$vin", 80),
            lastStoppedAtEpochMs = prefs.getLong("stopped_at_$vin", 0L),
        )
    }

    fun save(context: Context, vin: String, config: VirtualChargeLimitConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled_$vin", config.enabled)
            .putInt("target_$vin", config.targetPercent)
            .putLong("stopped_at_$vin", config.lastStoppedAtEpochMs)
            .apply()
    }

    /** Records that the worker just sent StopCharging for this VIN (starts the debounce window). */
    fun markStopped(context: Context, vin: String, nowMs: Long = System.currentTimeMillis()) {
        save(context, vin, load(context, vin).copy(lastStoppedAtEpochMs = nowMs))
    }
}
