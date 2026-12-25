package com.alara.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val acActive: Boolean = false,
    val chargeType: String? = null,
    val chargePowerKw: Double? = null,
    val outsideTempC: Double? = null,
) {
    /** True when every recorded vehicle measurement matches [other], ignoring [ts]. */
    fun hasSameStateAs(other: VehicleSnapshot): Boolean =
        mileageKm == other.mileageKm &&
            fuelPercent == other.fuelPercent &&
            socPercent == other.socPercent &&
            rangeKm == other.rangeKm &&
            latitude == other.latitude &&
            longitude == other.longitude &&
            address == other.address &&
            acActive == other.acActive &&
            chargeType == other.chargeType &&
            chargePowerKw == other.chargePowerKw &&
            outsideTempC == other.outsideTempC
}

/**
 * Collapses runs of 3+ consecutive identical snapshots (ignoring `ts`) down to just the
 * first and last snapshot of each plateau. Preserves exact arrival/departure timestamps,
 * trip detection, charging sessions, and charts while eliminating parked-poll bloat.
 */
fun List<VehicleSnapshot>.compactConsecutiveDuplicates(): List<VehicleSnapshot> {
    if (size <= 2) return this
    val out = ArrayList<VehicleSnapshot>(size)
    for (snap in this) {
        val n = out.size
        if (n >= 2 && out[n - 2].hasSameStateAs(out[n - 1]) && out[n - 1].hasSameStateAs(snap)) {
            out[n - 1] = snap
        } else {
            out += snap
        }
    }
    return out
}

data class DailyDistance(val day: LocalDate, val km: Double)

/** Detected refuel or EV recharge session (consecutive increases at the same odometer are merged). */
data class RefuelEvent(
    val ts: Long,
    val deltaPercent: Double,
    val toPercent: Double,
    val isElectric: Boolean,
    val mileageKm: Long?,
    val kmSincePrevious: Long?,
    val startTs: Long = ts,
    val fromPercent: Double = (toPercent - deltaPercent).coerceAtLeast(0.0),
    val acWasActive: Boolean = false,
    val chargeType: String? = null,
    /** Rough energy integrated from live `chargePowerKw` polls during the session (for cars that report it). */
    val integratedKwh: Double? = null,
    /** Average outside temperature (°C) observed during this session, if recorded. */
    val avgOutsideTempC: Double? = null,
) {
    /** Stable key used to attach per-session price & currency overrides. */
    val sessionKey: String
        get() = "${startTs}_${if (isElectric) "ev" else "fuel"}"
}

/** Local trip inferred from two snapshots at distinct parking positions. */
data class LocalTrip(
    val arrivedAtMs: Long,
    val fromAddress: String?,
    val toAddress: String?,
    val distanceKm: Long?,
)

/** Distinct historical parking stop derived from local snapshots. */
data class ParkingStop(
    val ts: Long,
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val mileageKm: Long?,
)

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
 * Estimated consumption per 100 km from the recorded level deltas and a known capacity:
 * litres of fuel for [CapacityUnit.Litres], kWh of charge for [CapacityUnit.KWh]. The level
 * read is the fuel gauge or the state of charge accordingly. Intervals with a refuel or
 * recharge (level going up) are skipped, as are implausible odometer jumps. Returns null
 * until at least 20 km of clean data exists.
 */
fun List<VehicleSnapshot>.estimatedConsumptionPer100Km(capacity: VehicleCapacity): Double? {
    if (capacity.value <= 0) return null
    val level: (VehicleSnapshot) -> Double? = when (capacity.unit) {
        CapacityUnit.Litres -> { snapshot -> snapshot.fuelPercent }
        CapacityUnit.KWh -> { snapshot -> snapshot.socPercent }
    }
    val sorted = sortedBy { it.ts }
    var used = 0.0
    var km = 0.0
    for (i in 1 until sorted.size) {
        val prev = sorted[i - 1]
        val cur = sorted[i]
        val startKm = prev.mileageKm ?: continue
        val endKm = cur.mileageKm ?: continue
        val startLevel = level(prev) ?: continue
        val endLevel = level(cur) ?: continue
        val distance = (endKm - startKm).toDouble()
        if (distance <= 0 || distance > 400) continue
        val drop = startLevel - endLevel
        if (drop < 0) continue // refuelled or recharged between the two samples
        used += drop / 100.0 * capacity.value
        km += distance
    }
    return if (km >= 20 && used > 0) used / km * 100 else null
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

/**
 * Detects refuel / EV recharge sessions from upward jumps (>= 8%) in fuel or battery level
 * between consecutive local snapshots. Returned newest-first.
 */
fun List<VehicleSnapshot>.refuelEvents(maxEvents: Int = 50): List<RefuelEvent> {
    val sorted = sortedBy { it.ts }
    if (sorted.size < 2) return emptyList()

    // Accumulate consecutive upward steps (even small 15-min AC charging polls of +2..7%)
    // at the same odometer into a single candidate session, then filter by total gain >= 8%.
    data class Pending(
        val startTs: Long,
        var endTs: Long,
        val fromPct: Double,
        var toPct: Double,
        val isElectric: Boolean,
        var mileageKm: Long?,
        var acWasActive: Boolean = false,
        var chargeType: String? = null,
        var integratedKwh: Double = 0.0,
        var tempSum: Double = 0.0,
        var tempCount: Int = 0,
    )

    val sessions = mutableListOf<Pending>()
    var active: Pending? = null

    fun flushActive() {
        val p = active ?: return
        if (p.toPct - p.fromPct >= 8.0) {
            sessions += p
        }
        active = null
    }

    for (i in 1 until sorted.size) {
        val prev = sorted[i - 1]
        val cur = sorted[i]
        val fuelJump = if (prev.fuelPercent != null && cur.fuelPercent != null) cur.fuelPercent - prev.fuelPercent else 0.0
        val socJump = if (prev.socPercent != null && cur.socPercent != null) cur.socPercent - prev.socPercent else 0.0

        val step = when {
            socJump >= 1.0 && socJump >= fuelJump -> Quad(socJump, prev.socPercent!!, cur.socPercent!!, true)
            fuelJump >= 1.0 -> Quad(fuelJump, prev.fuelPercent!!, cur.fuelPercent!!, false)
            else -> null
        }

        val curActive = active
        val sameOdoAsActive = curActive != null &&
            (cur.mileageKm == null || curActive.mileageKm == null || kotlin.math.abs(cur.mileageKm - curActive.mileageKm!!) <= 1L) &&
            (cur.ts - curActive.endTs) <= 12L * 60 * 60 * 1000

        if (step != null) {
            val (_, fromPct, toPct, isElectric) = step
            val dtHours = (cur.ts - prev.ts) / 3_600_000.0
            val stepPowerKw = when {
                prev.chargePowerKw != null && cur.chargePowerKw != null -> (prev.chargePowerKw + cur.chargePowerKw) / 2.0
                else -> cur.chargePowerKw ?: prev.chargePowerKw
            }
            val stepKwh = if (isElectric && stepPowerKw != null && stepPowerKw > 0.0 && dtHours in 0.0..1.0) {
                stepPowerKw * dtHours
            } else {
                0.0
            }
            if (curActive != null && curActive.isElectric == isElectric && sameOdoAsActive) {
                curActive.endTs = cur.ts
                curActive.toPct = maxOf(curActive.toPct, toPct)
                if (cur.mileageKm != null) curActive.mileageKm = cur.mileageKm
                if (cur.acActive) curActive.acWasActive = true
                if (cur.chargeType != null) curActive.chargeType = cur.chargeType
                curActive.integratedKwh += stepKwh
                cur.outsideTempC?.let { curActive.tempSum += it; curActive.tempCount += 1 }
            } else {
                flushActive()
                val sameOdoAsPrev = prev.mileageKm == null || cur.mileageKm == null ||
                    kotlin.math.abs(cur.mileageKm - prev.mileageKm) <= 1L
                val recentPrev = (cur.ts - prev.ts) <= 30L * 60 * 1000
                val anchorStartTs = if (sameOdoAsPrev && recentPrev) prev.ts else cur.ts
                val initTemp = cur.outsideTempC ?: prev.outsideTempC
                active = Pending(
                    startTs = anchorStartTs,
                    endTs = cur.ts,
                    fromPct = fromPct,
                    toPct = toPct,
                    isElectric = isElectric,
                    mileageKm = cur.mileageKm ?: prev.mileageKm,
                    acWasActive = cur.acActive,
                    chargeType = cur.chargeType ?: prev.chargeType,
                    integratedKwh = stepKwh,
                    tempSum = initTemp ?: 0.0,
                    tempCount = if (initTemp != null) 1 else 0,
                )
            }
        } else {
            // If the car stayed parked at the same odometer with unchanged level (e.g. a flat poll
            // during charging), keep the session open; flush if it drove away or level dropped.
            val levelDropped = curActive != null && (
                (curActive.isElectric && cur.socPercent != null && cur.socPercent < curActive.toPct - 2.0) ||
                    (!curActive.isElectric && cur.fuelPercent != null && cur.fuelPercent < curActive.toPct - 2.0)
                )
            if (!sameOdoAsActive || levelDropped) {
                flushActive()
            }
        }
    }
    flushActive()

    val events = mutableListOf<RefuelEvent>()
    var lastEventMileage: Long? = null
    for (s in sessions) {
        val kmSince = if (s.mileageKm != null && lastEventMileage != null) {
            (s.mileageKm!! - lastEventMileage).takeIf { it > 0 }
        } else {
            null
        }
        events += RefuelEvent(
            ts = s.endTs,
            deltaPercent = (s.toPct - s.fromPct).coerceAtLeast(0.0),
            toPercent = s.toPct,
            isElectric = s.isElectric,
            mileageKm = s.mileageKm,
            kmSincePrevious = kmSince,
            startTs = s.startTs,
            fromPercent = s.fromPct,
            acWasActive = s.acWasActive,
            chargeType = s.chargeType,
            integratedKwh = s.integratedKwh.takeIf { it > 0.5 },
            avgOutsideTempC = if (s.tempCount > 0) s.tempSum / s.tempCount else null,
        )
        if (s.mileageKm != null) lastEventMileage = s.mileageKm
    }
    return events.asReversed().take(maxEvents)
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

/**
 * Derives recent local trips / parking transitions whenever consecutive snapshots with GPS
 * coordinates are > 150 m apart (or odometer increased >= 1 km). Returned newest-first.
 */
fun List<VehicleSnapshot>.tripJournal(maxTrips: Int = 8): List<LocalTrip> {
    val sorted = sortedBy { it.ts }
    val trips = mutableListOf<LocalTrip>()
    var prevStop: VehicleSnapshot? = null
    for (cur in sorted) {
        val lat = cur.latitude ?: continue
        val lon = cur.longitude ?: continue
        val prev = prevStop
        if (prev != null && prev.latitude != null && prev.longitude != null) {
            val movedM = haversineMeters(prev.latitude, prev.longitude, lat, lon)
            val odoDelta = if (cur.mileageKm != null && prev.mileageKm != null) {
                (cur.mileageKm - prev.mileageKm).takeIf { it > 0 }
            } else {
                null
            }
            if (movedM > 150.0 || (odoDelta != null && odoDelta >= 2L)) {
                trips += LocalTrip(
                    arrivedAtMs = cur.ts,
                    fromAddress = prev.address?.substringBefore(','),
                    toAddress = cur.address?.substringBefore(','),
                    distanceKm = odoDelta,
                )
                prevStop = cur
            }
        } else {
            prevStop = cur
        }
    }
    return trips.asReversed().take(maxTrips)
}

/**
 * Distinct historical parking stops (> 150 m apart from the previous recorded stop),
 * returned newest-first.
 */
fun List<VehicleSnapshot>.parkingStops(maxStops: Int = 15): List<ParkingStop> {
    val sorted = sortedBy { it.ts }
    val stops = mutableListOf<ParkingStop>()
    for (cur in sorted) {
        val lat = cur.latitude ?: continue
        val lon = cur.longitude ?: continue
        val last = stops.lastOrNull()
        if (last == null || haversineMeters(last.latitude, last.longitude, lat, lon) > 150.0) {
            stops += ParkingStop(
                ts = cur.ts,
                latitude = lat,
                longitude = lon,
                address = cur.address,
                mileageKm = cur.mileageKm,
            )
        }
    }
    return stops.asReversed().take(maxStops)
}

/** Great-circle distance in metres between two WGS-84 coordinates. */
fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}
