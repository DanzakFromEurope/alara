package com.bettermyskoda.core.model

import kotlin.math.roundToInt

/**
 * Distance unit system used across the UI.
 * All API payloads and local snapshots remain in kilometres; conversion happens at display time.
 */
enum class DistanceUnit(
    val label: String,
    val shortUnit: String,
    val speedUnit: String,
    val perHundredLabel: String,
) {
    Metric(
        label = "Metric (km)",
        shortUnit = "km",
        speedUnit = "km/h",
        perHundredLabel = "100 km",
    ),
    Imperial(
        label = "Imperial (mi)",
        shortUnit = "mi",
        speedUnit = "mph",
        perHundredLabel = "100 mi",
    );

    fun convert(km: Double): Double = when (this) {
        Metric -> km
        Imperial -> km * KM_TO_MILES
    }

    fun formatDistance(km: Double): String = "${convert(km).roundToInt()} $shortUnit"

    fun formatDistance(km: Int): String = "${convert(km.toDouble()).roundToInt()} $shortUnit"

    fun formatDistance(km: Long): String = "${convert(km.toDouble()).roundToInt()} $shortUnit"

    fun formatRate(kmPerHour: Double): String = "${convert(kmPerHour).roundToInt()} $speedUnit"

    /** Converts a per-100-km figure (e.g. cost/100 km or kWh/100 km) to per-100-mi when Imperial. */
    fun convertPer100(per100Km: Double): Double = when (this) {
        Metric -> per100Km
        Imperial -> per100Km / KM_TO_MILES
    }

    companion object {
        private const val KM_TO_MILES = 0.621371192
    }
}
