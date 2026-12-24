package com.alara.app.data

import android.content.Context
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * Dual-tariff (off-peak) electricity pricing for home charging.
 *
 * Many energy contracts bill a cheaper rate during night hours and all weekend. When
 * [enabled], electric charging sessions are priced with [offPeakPricePerKwh] inside the
 * off-peak window and [peakPricePerKwh] outside it, instead of the flat default price.
 *
 * - [offPeakStartHour] / [offPeakEndHour]: hour-of-day bounds (0..23) of the cheap window.
 *   When start > end the window wraps past midnight (e.g. 22 -> 6 covers 22:00-06:00).
 * - [weekendAllDayOffPeak]: Saturday & Sunday count as off-peak for the whole day.
 */
data class ElectricityTariffConfig(
    val enabled: Boolean = false,
    val peakPricePerKwh: Double? = null,
    val offPeakPricePerKwh: Double? = null,
    val offPeakStartHour: Int = 22,
    val offPeakEndHour: Int = 6,
    val weekendAllDayOffPeak: Boolean = true,
) {

    /** True when [epochMs] falls inside the off-peak window (local time zone). */
    fun isOffPeak(epochMs: Long): Boolean {
        val dateTime = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        if (weekendAllDayOffPeak &&
            (dateTime.dayOfWeek == DayOfWeek.SATURDAY || dateTime.dayOfWeek == DayOfWeek.SUNDAY)
        ) {
            return true
        }
        val hour = dateTime.hour
        return if (offPeakStartHour <= offPeakEndHour) {
            hour in offPeakStartHour until offPeakEndHour
        } else {
            hour >= offPeakStartHour || hour < offPeakEndHour
        }
    }

    /**
     * Price per kWh to use for a charging session spanning [startTs]..[endTs], classified by
     * the session midpoint. Null when the tariff is disabled or the matching rate is unset.
     */
    fun effectivePriceForSession(startTs: Long, endTs: Long): Double? {
        if (!enabled) return null
        return if (isOffPeak((startTs + endTs) / 2)) offPeakPricePerKwh else peakPricePerKwh
    }

    /**
     * Money saved by charging [kwh] inside the off-peak window instead of at the peak rate.
     * Zero when the tariff is disabled, the session is not off-peak, or rates are missing
     * or inverted (off-peak not cheaper than peak).
     */
    fun offPeakSavings(kwh: Double, startTs: Long, endTs: Long): Double {
        if (!enabled || kwh <= 0.0) return 0.0
        val peak = peakPricePerKwh
        val offPeak = offPeakPricePerKwh
        if (peak != null && offPeak != null && peak > offPeak && isOffPeak((startTs + endTs) / 2)) {
            return kwh * (peak - offPeak)
        }
        return 0.0
    }
}

/** Persists the dual-tariff config in SharedPreferences (single global config, not per VIN). */
object ElectricityTariffStore {
    private const val PREFS = "electricity_tariff_v1"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PEAK_PRICE = "peak_price_per_kwh"
    private const val KEY_OFF_PEAK_PRICE = "off_peak_price_per_kwh"
    private const val KEY_START_HOUR = "off_peak_start_hour"
    private const val KEY_END_HOUR = "off_peak_end_hour"
    private const val KEY_WEEKEND = "weekend_all_day_off_peak"

    fun load(context: Context): ElectricityTariffConfig {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ElectricityTariffConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            peakPricePerKwh = sp.getString(KEY_PEAK_PRICE, null)?.toDoubleOrNull(),
            offPeakPricePerKwh = sp.getString(KEY_OFF_PEAK_PRICE, null)?.toDoubleOrNull(),
            offPeakStartHour = sp.getInt(KEY_START_HOUR, 22).coerceIn(0, 23),
            offPeakEndHour = sp.getInt(KEY_END_HOUR, 6).coerceIn(0, 23),
            weekendAllDayOffPeak = sp.getBoolean(KEY_WEEKEND, true),
        )
    }

    fun save(context: Context, config: ElectricityTariffConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            putBoolean(KEY_ENABLED, config.enabled)
            if (config.peakPricePerKwh != null) {
                putString(KEY_PEAK_PRICE, config.peakPricePerKwh.toString())
            } else {
                remove(KEY_PEAK_PRICE)
            }
            if (config.offPeakPricePerKwh != null) {
                putString(KEY_OFF_PEAK_PRICE, config.offPeakPricePerKwh.toString())
            } else {
                remove(KEY_OFF_PEAK_PRICE)
            }
            putInt(KEY_START_HOUR, config.offPeakStartHour.coerceIn(0, 23))
            putInt(KEY_END_HOUR, config.offPeakEndHour.coerceIn(0, 23))
            putBoolean(KEY_WEEKEND, config.weekendAllDayOffPeak)
            apply()
        }
    }
}
