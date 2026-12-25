package com.alara.core.storage

import android.content.Context
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * Per-VIN off-peak / scheduled charging preference.
 * On native MEB/PHEV cars with `setChargeMode`, toggling switches the car's native charge mode.
 * On older EVs without `availableChargeModes` (e.g. CitigoE iV), [VehicleSyncWorker] pauses
 * charging outside the off-peak window and resumes it when off-peak begins.
 */
data class SmartChargeScheduleConfig(
    val offPeakOnly: Boolean = false,
    val startHour: Int = 22,
    val endHour: Int = 6,
    val allDayWeekends: Boolean = true,
    val homeOnly: Boolean = true,
    val lastActionAtEpochMs: Long = 0L,
) {
    fun isInOffPeakWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
        val dt = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        if (allDayWeekends && (dt.dayOfWeek == DayOfWeek.SATURDAY || dt.dayOfWeek == DayOfWeek.SUNDAY)) {
            return true
        }
        val h = dt.hour
        return if (startHour <= endHour) {
            h in startHour until endHour
        } else {
            h >= startHour || h < endHour
        }
    }

    fun windowLabel(): String {
        val base = "%02d:00–%02d:00".format(startHour, endHour)
        return if (allDayWeekends) "$base + wknd" else base
    }
}

object SmartChargeScheduleStore {
    private const val PREFS_NAME = "smart_charge_schedule_v1"

    fun load(context: Context, vin: String): SmartChargeScheduleConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SmartChargeScheduleConfig(
            offPeakOnly = p.getBoolean("offpeak_$vin", false),
            startHour = p.getInt("start_$vin", 22).coerceIn(0, 23),
            endHour = p.getInt("end_$vin", 6).coerceIn(0, 23),
            allDayWeekends = p.getBoolean("wknd_$vin", true),
            homeOnly = p.getBoolean("home_$vin", true),
            lastActionAtEpochMs = p.getLong("last_act_$vin", 0L),
        )
    }

    fun save(context: Context, vin: String, config: SmartChargeScheduleConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("offpeak_$vin", config.offPeakOnly)
            .putInt("start_$vin", config.startHour.coerceIn(0, 23))
            .putInt("end_$vin", config.endHour.coerceIn(0, 23))
            .putBoolean("wknd_$vin", config.allDayWeekends)
            .putBoolean("home_$vin", config.homeOnly)
            .putLong("last_act_$vin", config.lastActionAtEpochMs)
            .apply()
    }

    fun markAction(context: Context, vin: String, nowMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong("last_act_$vin", nowMs)
            .apply()
    }

    fun loadAll(context: Context): Map<String, SmartChargeScheduleConfig> {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val vins = p.all.keys
            .filter { it.startsWith("offpeak_") }
            .map { it.removePrefix("offpeak_") }
            .distinct()
        return vins.associateWith { load(context, it) }
    }
}
