package com.bettermyskoda.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One point-in-time reading of a car, recorded locally every time we fetch a fresh
 * state. The public API has no trip/statistics endpoints, so driving data is rebuilt
 * from these snapshots (install-time onward only).
 */
data class VehicleSnapshot(
    val ts: Long,
    val mileageKm: Long?,
    val fuelPercent: Double?,
    val socPercent: Double?,
    val rangeKm: Double?,
)

data class DailyDistance(val day: LocalDate, val km: Double)

/** Distance driven per local day, inferred from positive odometer deltas between snapshots. */
fun List<VehicleSnapshot>.dailyDistances(): List<DailyDistance> = groupByDay { prev, cur ->
    val a = prev.mileageKm
    val b = cur.mileageKm
    if (a == null || b == null) null else (b - a).toDouble().takeIf { it > 0 }
}

/** Distance driven since [fromTs] (sum of positive odometer deltas after that time). */
fun List<VehicleSnapshot>.distanceSince(fromTs: Long): Double = sumDeltas { prev, cur ->
    if (cur.ts < fromTs) null else {
        val a = prev.mileageKm
        val b = cur.mileageKm
        if (a == null || b == null) null else (b - a).toDouble().takeIf { it > 0 }
    }
}

/**
 * Estimated fuel consumption in l/100 km from the recorded fuel-level deltas and the
 * owner's tank size. Intervals with a refuel (level going up) or an implausible
 * odometer jump are skipped. Returns null until at least 20 km of clean data exists.
 */
fun List<VehicleSnapshot>.estimatedConsumptionPer100Km(tankCapacityLitres: Double): Double? {
    if (tankCapacityLitres <= 0) return null
    val sorted = sortedBy { it.ts }
    var litres = 0.0
    var km = 0.0
    for (i in 1 until sorted.size) {
        val prev = sorted[i - 1]
        val cur = sorted[i]
        val startKm = prev.mileageKm ?: continue
        val endKm = cur.mileageKm ?: continue
        val startFuel = prev.fuelPercent ?: continue
        val endFuel = cur.fuelPercent ?: continue
        val distance = (endKm - startKm).toDouble()
        if (distance <= 0 || distance > 400) continue
        val drop = startFuel - endFuel
        if (drop < 0) continue // refuelled between the two samples
        litres += drop / 100.0 * tankCapacityLitres
        km += distance
    }
    return if (km >= 20 && litres > 0) litres / km * 100 else null
}

private fun List<VehicleSnapshot>.groupByDay(delta: (VehicleSnapshot, VehicleSnapshot) -> Double?): List<DailyDistance> {
    val sorted = sortedBy { it.ts }
    val perDay = mutableMapOf<LocalDate, Double>()
    for (i in 1 until sorted.size) {
        val d = delta(sorted[i - 1], sorted[i]) ?: continue
        val day = Instant.ofEpochMilli(sorted[i].ts).atZone(ZoneId.systemDefault()).toLocalDate()
        perDay[day] = (perDay[day] ?: 0.0) + d
    }
    return perDay.map { (day, km) -> DailyDistance(day, km) }.sortedBy { it.day }
}

private fun List<VehicleSnapshot>.sumDeltas(delta: (VehicleSnapshot, VehicleSnapshot) -> Double?): Double {
    val sorted = sortedBy { it.ts }
    var total = 0.0
    for (i in 1 until sorted.size) {
        total += delta(sorted[i - 1], sorted[i]) ?: 0.0
    }
    return total
}
