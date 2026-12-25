package com.alara.core.model

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.WeekFields

/** A single driving segment inferred from two consecutive odometer snapshots. */
data class DetectedTrip(
    val startTs: Long,
    val endTs: Long,
    val distanceKm: Long,
    /** Positive % of battery/fuel consumed; null when refuelled/charged or unavailable. */
    val energyDeltaPct: Double?,
    val isElectric: Boolean,
    /** kWh or L consumed when capacity is known. */
    val estimatedUnits: Double?,
    /** kWh/100 km or L/100 km; null when outside sane bounds. */
    val consumptionPer100Km: Double?,
    val avgOutsideTempC: Double?,
    val startLat: Double?,
    val startLon: Double?,
    val endLat: Double?,
    val endLon: Double?,
    val startAddress: String? = null,
    val endAddress: String? = null,
)

/** Distance-weighted average consumption for one ISO week. */
data class WeeklyEfficiency(
    val weekLabel: String,
    val weekStartMs: Long,
    val totalKm: Long,
    val avgPer100Km: Double,
    val isElectric: Boolean,
)

/**
 * Rebuilds individual trips from consecutive snapshots with a positive odometer delta.
 * The level drop between the two snapshots (battery % for EVs, fuel % for ICE) gives the
 * energy used; combined with a known tank/battery capacity this yields per-trip consumption.
 * Returned newest-first, capped at [maxTrips].
 */
fun List<VehicleSnapshot>.detectTrips(
    capacityUnits: Double?,
    isElectricHint: Boolean,
    maxTrips: Int = 50,
): List<DetectedTrip> {
    val sorted = sortedBy { it.ts }
    val trips = mutableListOf<DetectedTrip>()

    for (i in 1 until sorted.size) {
        val prev = sorted[i - 1]
        val cur = sorted[i]
        val prevOdo = prev.mileageKm ?: continue
        val curOdo = cur.mileageKm ?: continue
        val deltaKm = curOdo - prevOdo
        if (deltaKm !in 1L..1500L) continue

        val isElectric = when {
            prev.socPercent != null && cur.socPercent != null && prev.socPercent > cur.socPercent -> true
            prev.fuelPercent != null && cur.fuelPercent != null && prev.fuelPercent > cur.fuelPercent -> false
            else -> isElectricHint
        }

        // Level drop only counts when the gauge went down — a rise means refuel/recharge.
        // Some cars (e.g. CitigoE iV) update SoC a few minutes before odometer catches up, so if
        // `prev` and `cur` have the same level, look back up to 60 min at `prevOdo` for the pre-trip level.
        val rawStart: Double? = if (isElectric) prev.socPercent else prev.fuelPercent
        val endLevel: Double? = if (isElectric) cur.socPercent else cur.fuelPercent
        val startLevel: Double? = if (rawStart != null && endLevel != null && rawStart <= endLevel) {
            var best: Double = rawStart
            var j = i - 2
            while (j >= 0 && sorted[j].mileageKm == prevOdo && cur.ts - sorted[j].ts <= 60L * 60_000L) {
                val cand = if (isElectric) sorted[j].socPercent else sorted[j].fuelPercent
                if (cand != null && cand > best) {
                    best = cand
                }
                j--
            }
            best
        } else {
            rawStart
        }
        val dropPct: Double? = if (startLevel != null && endLevel != null) {
            (startLevel - endLevel).takeIf { it > 0.0 }
        } else {
            null
        }

        val estimatedUnits = if (dropPct != null && capacityUnits != null && capacityUnits > 0.0) {
            (dropPct / 100.0) * capacityUnits
        } else {
            null
        }

        val consumptionPer100Km = estimatedUnits
            ?.let { it / deltaKm.toDouble() * 100.0 }
            ?.takeIf { if (isElectric) it in 5.0..60.0 else it in 2.0..25.0 }

        val avgTemp = when {
            prev.outsideTempC != null && cur.outsideTempC != null ->
                (prev.outsideTempC + cur.outsideTempC) / 2.0
            else -> prev.outsideTempC ?: cur.outsideTempC
        }

        trips += DetectedTrip(
            startTs = prev.ts,
            endTs = cur.ts,
            distanceKm = deltaKm,
            energyDeltaPct = dropPct,
            isElectric = isElectric,
            estimatedUnits = estimatedUnits,
            consumptionPer100Km = consumptionPer100Km,
            avgOutsideTempC = avgTemp,
            startLat = prev.latitude,
            startLon = prev.longitude,
            endLat = cur.latitude,
            endLon = cur.longitude,
            startAddress = prev.address?.takeIf { it.isNotBlank() },
            endAddress = cur.address?.takeIf { it.isNotBlank() },
        )
    }

    return trips.asReversed().take(maxTrips)
}

/**
 * Groups trips with a valid [DetectedTrip.consumptionPer100Km] by ISO week and computes a
 * distance-weighted average consumption per week. Returned chronological (oldest → newest),
 * capped at [maxWeeks] most recent weeks.
 */
fun List<DetectedTrip>.weeklyEfficiencyTrends(maxWeeks: Int = 8): List<WeeklyEfficiency> {
    val valid = filter { it.consumptionPer100Km != null }
    if (valid.isEmpty()) return emptyList()

    val zone = ZoneId.systemDefault()
    val weekFields = WeekFields.ISO

    val byWeek = valid.groupBy { trip ->
        val date = Instant.ofEpochMilli(trip.endTs).atZone(zone).toLocalDate()
        date.get(weekFields.weekBasedYear()) to date.get(weekFields.weekOfWeekBasedYear())
    }

    return byWeek.map { (key, weekTrips) ->
        val (_, weekOfYear) = key
        val firstTrip = weekTrips.minByOrNull { it.endTs }!!
        val weekStartDate = Instant.ofEpochMilli(firstTrip.endTs)
            .atZone(zone)
            .toLocalDate()
            .with(weekFields.dayOfWeek(), 1)
        val weekStartMs = weekStartDate.atStartOfDay(zone).toInstant().toEpochMilli()

        val totalKm = weekTrips.sumOf { it.distanceKm }
        val weightedSum = weekTrips.sumOf { (it.consumptionPer100Km ?: 0.0) * it.distanceKm.toDouble() }
        val avgPer100 = if (totalKm > 0L) weightedSum / totalKm.toDouble() else 0.0

        WeeklyEfficiency(
            weekLabel = "W$weekOfYear",
            weekStartMs = weekStartMs,
            totalKm = totalKm,
            avgPer100Km = avgPer100,
            isElectric = weekTrips.first().isElectric,
        )
    }.sortedBy { it.weekStartMs }.takeLast(maxWeeks)
}
