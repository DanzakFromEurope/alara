package com.bettermyskoda.core.model

/**
 * One owner-verified charging session fed into battery calibration.
 * Only electric sessions with an actual billed kWh value are passed in.
 */
data class CalibrationSession(
    val deltaPercent: Double,
    val toPercent: Double,
    val actualUnits: Double,
    val acWasActive: Boolean = false,
    val chargeType: String? = null,
    /** True for owner-entered billed kWh; false for auto-integrated live `chargePowerKw` telemetry. */
    val isManual: Boolean = true,
    /** Average outside temperature (°C) during the session, used to adjust charging efficiency. */
    val outsideTempC: Double? = null,
    /** Session end timestamp (epoch ms), used for recency weighting and calibration reset. */
    val ts: Long = 0L,
)

/**
 * Learned charging & battery-health estimates derived from real billed kWh sessions.
 *
 * - [wallKwhPer100Ac] / [wallKwhPer100Dc] / [wallKwhPer100Pooled]: calibrated wall kWh per 100% SoC
 *   (absorbs both charger losses and battery degradation — ideal for cost/kWh estimation).
 * - [estimatedUsableKwh] / [estimatedSohPercent]: rough net usable capacity & State of Health (%)
 *   after factoring out typical charger efficiency (~89% AC, ~95% DC).
 */
data class BatteryCalibration(
    val wallKwhPer100Ac: Double? = null,
    val wallKwhPer100Dc: Double? = null,
    val wallKwhPer100Pooled: Double? = null,
    val wallSampleCount: Int = 0,
    val estimatedUsableKwh: Double? = null,
    val estimatedSohPercent: Double? = null,
    val healthSampleCount: Int = 0,
) {
    fun wallKwhPer100For(chargeType: String?): Double? = when (chargeType?.uppercase()) {
        "DC" -> wallKwhPer100Dc ?: wallKwhPer100Pooled
        "AC" -> wallKwhPer100Ac ?: wallKwhPer100Pooled
        else -> wallKwhPer100Pooled
    }
}

private const val DEFAULT_AC_EFFICIENCY = 0.85
private const val DEFAULT_DC_EFFICIENCY = 0.94
private const val MIN_WALL_DELTA_PCT = 25.0
private const val MIN_HEALTH_DELTA_PCT = 25.0
private const val MAX_HEALTH_TO_PCT = 99.0
private const val MIN_WALL_SAMPLES = 2
private const val MIN_HEALTH_SAMPLES = 3

/**
 * Temperature-adjusted wall-to-battery charging efficiency.
 * Cold batteries have higher internal resistance and slower AC/DC efficiency;
 * warm weather (~15 °C+) approaches optimal onboard charger efficiency.
 */
fun chargingEfficiency(chargeType: String?, outsideTempC: Double?): Double {
    val isDc = chargeType?.uppercase() == "DC"
    val t = outsideTempC ?: return if (isDc) DEFAULT_DC_EFFICIENCY else DEFAULT_AC_EFFICIENCY
    return if (isDc) {
        when {
            t >= 15.0 -> 0.95
            t >= 5.0 -> 0.93 + (t - 5.0) / 10.0 * 0.02
            t >= -5.0 -> 0.90 + (t + 5.0) / 10.0 * 0.03
            else -> 0.89
        }
    } else {
        when {
            t >= 15.0 -> 0.88
            t >= 5.0 -> 0.85 + (t - 5.0) / 10.0 * 0.03
            t >= -5.0 -> 0.81 + (t + 5.0) / 10.0 * 0.04
            else -> 0.80
        }
    }
}

/** Computes calibrated wall-kWh/100% and estimated battery health from clean sessions (up to 50, recency-weighted). */
fun computeBatteryCalibration(
    sessions: List<CalibrationSession>,
    factoryUsableKwh: Double?,
    nowMs: Long = System.currentTimeMillis(),
    resetAfterEpochMs: Long = 0L,
): BatteryCalibration {
    val cleanWall = sessions.filter {
        !it.acWasActive &&
            it.actualUnits > 0.0 &&
            it.deltaPercent >= MIN_WALL_DELTA_PCT &&
            (resetAfterEpochMs <= 0L || it.ts <= 0L || it.ts >= resetAfterEpochMs)
    }
    if (cleanWall.isEmpty()) return BatteryCalibration()

    fun weightFor(s: CalibrationSession): Double {
        val manualFactor = if (s.isManual) 1.0 else 0.4
        val recencyFactor = if (s.ts > 0L && nowMs > s.ts) {
            val ageDays = (nowMs - s.ts) / (24.0 * 60.0 * 60.0 * 1000.0)
            Math.pow(0.5, ageDays / 90.0).coerceAtLeast(0.15)
        } else {
            1.0
        }
        return s.deltaPercent * manualFactor * recencyFactor
    }

    fun weightedWall(list: List<CalibrationSession>): Double? {
        if (list.size < MIN_WALL_SAMPLES) return null
        return weightedMedian(list.map { (it.actualUnits / (it.deltaPercent / 100.0)) to weightFor(it) })
    }

    val acList = cleanWall.filter { it.chargeType?.uppercase() == "AC" }
    val dcList = cleanWall.filter { it.chargeType?.uppercase() == "DC" }
    val wallAc = weightedWall(acList)
    val wallDc = weightedWall(dcList)
    val wallPooled = weightedWall(cleanWall)

    val cleanHealth = cleanWall.filter {
        it.deltaPercent >= MIN_HEALTH_DELTA_PCT && it.toPercent < MAX_HEALTH_TO_PCT
    }
    val rawEstUsable = if (cleanHealth.size >= MIN_HEALTH_SAMPLES) {
        weightedMedian(
            cleanHealth.map { s ->
                val eff = chargingEfficiency(s.chargeType, s.outsideTempC)
                ((s.actualUnits * eff) / (s.deltaPercent / 100.0)) to weightFor(s)
            },
        )
    } else {
        null
    }
    val estUsable = if (rawEstUsable != null && factoryUsableKwh != null && factoryUsableKwh > 0.0) {
        rawEstUsable.coerceAtMost(factoryUsableKwh)
    } else {
        rawEstUsable
    }
    val estSoh = if (estUsable != null && factoryUsableKwh != null && factoryUsableKwh > 0.0) {
        ((estUsable / factoryUsableKwh) * 100.0).coerceIn(40.0, 100.0)
    } else {
        null
    }

    return BatteryCalibration(
        wallKwhPer100Ac = wallAc,
        wallKwhPer100Dc = wallDc,
        wallKwhPer100Pooled = wallPooled,
        wallSampleCount = cleanWall.size,
        estimatedUsableKwh = estUsable,
        estimatedSohPercent = estSoh,
        healthSampleCount = cleanHealth.size,
    )
}

private fun weightedMedian(samples: List<Pair<Double, Double>>): Double? {
    if (samples.isEmpty()) return null
    val sorted = samples.sortedBy { it.first }
    val totalWeight = sorted.sumOf { it.second }
    if (totalWeight <= 0.0) return sorted[sorted.size / 2].first
    val half = totalWeight / 2.0
    var acc = 0.0
    for ((value, weight) in sorted) {
        acc += weight
        if (acc >= half) return value
    }
    return sorted.last().first
}
