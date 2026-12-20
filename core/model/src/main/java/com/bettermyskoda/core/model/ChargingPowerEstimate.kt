package com.bettermyskoda.core.model

/** One point of a charging curve rebuilt from the snapshots we recorded ourselves. */
data class ChargeCurvePoint(
    val ts: Long,
    val levelPercent: Double,
    val powerKw: Double?,
    val powerEstimated: Boolean,
)

/**
 * Charging curve between [fromTs] and [toTs], rebuilt from local snapshots. Level is the state of
 * charge (or fuel level for combustion cars). Power is the car's own reading where it reports one;
 * otherwise it is derived from the level slope between two consecutive snapshots and
 * [capacityKwh], and flagged as estimated so the UI can say so.
 */
fun List<VehicleSnapshot>.chargeCurve(fromTs: Long, toTs: Long, capacityKwh: Double?): List<ChargeCurvePoint> {
    val samples = filter { it.ts in fromTs..toTs }
        .mapNotNull { snapshot -> (snapshot.socPercent ?: snapshot.fuelPercent)?.let { snapshot to it } }
        .sortedBy { it.first.ts }
    return samples.mapIndexed { index, (snapshot, level) ->
        val reported = snapshot.chargePowerKw?.takeIf { it > 0.0 }
        val estimated = if (reported == null && capacityKwh != null) {
            samples.getOrNull(index - 1)?.let { (previous, previousLevel) ->
                slopePowerKw(previous.ts, previousLevel, snapshot.ts, level, capacityKwh)
            }
        } else {
            null
        }
        ChargeCurvePoint(
            ts = snapshot.ts,
            levelPercent = level,
            powerKw = reported ?: estimated,
            powerEstimated = reported == null && estimated != null,
        )
    }
}

/**
 * Average charging power over the last [windowMs], derived from the state-of-charge slope of our
 * own snapshots. Meant for cars that report neither power nor time to full. Null when there is
 * too little history, the level is not rising, or the result is implausible.
 */
fun List<VehicleSnapshot>.recentChargePowerKw(capacityKwh: Double?, windowMs: Long, nowMs: Long): Double? {
    if (capacityKwh == null) return null
    val window = filter { it.ts >= nowMs - windowMs && it.socPercent != null }.sortedBy { it.ts }
    if (window.size < 2) return null
    val first = window.first()
    val last = window.last()
    return slopePowerKw(first.ts, first.socPercent!!, last.ts, last.socPercent!!, capacityKwh)
}

/** Power implied by a level gain over a time span, or null when the span says nothing usable. */
private fun slopePowerKw(fromTs: Long, fromLevel: Double, toTs: Long, toLevel: Double, capacityKwh: Double): Double? {
    val dtHours = (toTs - fromTs) / 3_600_000.0
    val gain = toLevel - fromLevel
    if (dtHours <= 0.0 || dtHours > MAX_SLOPE_GAP_HOURS || gain <= 0.0) return null
    return (gain / 100.0 * capacityKwh / dtHours).takeIf { it in MIN_POWER_KW..MAX_POWER_KW }
}

private const val MIN_POWER_KW = 0.2
private const val MAX_POWER_KW = 350.0

/** Matches the longest gap `refuelEvents` still merges into one session, so a curve never spans
 *  further than the session it belongs to. Over a long gap the result is an average, not a peak. */
private const val MAX_SLOPE_GAP_HOURS = 12.0
