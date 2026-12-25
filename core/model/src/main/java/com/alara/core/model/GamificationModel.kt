package com.alara.core.model

import kotlin.math.roundToInt

data class GamificationBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val unlocked: Boolean,
    val progress: Float,
    val progressLabel: String,
)

data class GamificationSummary(
    val ecoScore: Int,
    val tierLabel: String,
    val currentEcoStreak: Int,
    val bestEcoStreak: Int,
    val bestTripConsumption: Double?,
    val isElectric: Boolean,
    val longestTripKm: Long?,
    val bestWeekConsumption: Double?,
    val badges: List<GamificationBadge>,
) {
    val unlockedCount: Int get() = badges.count { it.unlocked }
}

/**
 * Pure local gamification engine built on top of [DetectedTrip], [VehicleSnapshot] history,
 * off-peak charging counts, CO₂ savings, fleet size, and service log counts.
 */
object GamificationCalculator {

    fun compute(
        trips: List<DetectedTrip>,
        isElectric: Boolean,
        overallAvgConsumption: Double?,
        totalTrackedKm: Double,
        co2SavedKg: Double,
        offPeakSessionCount: Int,
        totalElectricSessionCount: Int,
        serviceLogCount: Int,
        fleetCarCount: Int,
    ): GamificationSummary {
        // Trips are returned newest-first by detectTrips(); compute chronological streaks.
        val chronoTrips = trips.asReversed()
        val ratedTrips = chronoTrips.filter { it.consumptionPer100Km != null }
        val avgRef = overallAvgConsumption ?: ratedTrips
            .takeIf { it.isNotEmpty() }
            ?.let { list ->
                val km = list.sumOf { it.distanceKm }.coerceAtLeast(1L).toDouble()
                list.sumOf { (it.consumptionPer100Km ?: 0.0) * it.distanceKm } / km
            }

        var currentStreak = 0
        var bestStreak = 0
        if (avgRef != null && avgRef > 0.0) {
            for (t in ratedTrips) {
                val c = t.consumptionPer100Km ?: continue
                if (c <= avgRef * 1.02) {
                    currentStreak++
                    if (currentStreak > bestStreak) bestStreak = currentStreak
                } else {
                    currentStreak = 0
                }
            }
        }

        val bestTripConsumption = ratedTrips
            .filter { it.distanceKm >= 5L }
            .minOfOrNull { it.consumptionPer100Km!! }
            ?: ratedTrips.minOfOrNull { it.consumptionPer100Km!! }
        val longestTripKm = trips.maxOfOrNull { it.distanceKm }
        val bestWeekConsumption = trips.weeklyEfficiencyTrends().minOfOrNull { it.avgConsumptionPer100Km }

        // Eco-Score (0–100):
        // - Base 55 when we have trips (or 50 if none yet)
        // - Efficiency vs average (up to +25 / -20)
        // - Streak bonus (up to +10)
        // - Off-peak charging bonus for EV/PHEV (up to +10)
        val recent10 = ratedTrips.takeLast(10)
        val efficiencyDeltaScore = if (avgRef != null && avgRef > 0.0 && recent10.isNotEmpty()) {
            val recentAvg = recent10.mapNotNull { it.consumptionPer100Km }.average()
            val ratio = (avgRef - recentAvg) / avgRef // positive = more efficient than avg
            (ratio * 120.0).coerceIn(-20.0, 25.0)
        } else {
            0.0
        }
        val streakBonus = (currentStreak * 3.0).coerceAtMost(10.0)
        val offPeakBonus = if (isElectric && totalElectricSessionCount > 0) {
            (offPeakSessionCount.toDouble() / totalElectricSessionCount.toDouble() * 10.0).coerceAtMost(10.0)
        } else if (!isElectric && bestStreak >= 2) {
            5.0
        } else {
            0.0
        }
        val rawScore = if (trips.isEmpty()) 50 else (60.0 + efficiencyDeltaScore + streakBonus + offPeakBonus).roundToInt()
        val ecoScore = rawScore.coerceIn(10, 100)

        val tierLabel = when {
            ecoScore >= 85 -> "RS Eco"
            ecoScore >= 72 -> "Gold"
            ecoScore >= 58 -> "Silver"
            else -> "Starter"
        }

        val badges = buildList {
            // Tiered Distance badges
            val distanceTiers = listOf(
                100 to "First 100 km",
                500 to "500 km Explorer",
                1_000 to "1,000 km Club",
                5_000 to "5,000 km Voyager",
                10_000 to "10,000 km Legend",
            )
            distanceTiers.forEach { (kmTarget, title) ->
                val clamped = totalTrackedKm.coerceAtMost(kmTarget.toDouble())
                add(
                    GamificationBadge(
                        id = "dist_$kmTarget",
                        title = title,
                        subtitle = "Track $kmTarget km in Alara",
                        category = "Distance",
                        unlocked = totalTrackedKm >= kmTarget,
                        progress = (clamped / kmTarget).toFloat().coerceIn(0f, 1f),
                        progressLabel = "${totalTrackedKm.roundToInt()} / $kmTarget km",
                    ),
                )
            }

            // Tiered CO₂ saved badges (EV/PHEV)
            if (isElectric) {
                val co2Tiers = listOf(
                    25 to "25 kg CO₂ Saved",
                    50 to "50 kg Carbon Cutter",
                    100 to "100 kg Green Driver",
                    250 to "250 kg Eco Champion",
                    500 to "500 kg Climate Hero",
                    1_000 to "1 Tonne Zero-Tailpipe",
                )
                co2Tiers.forEach { (kgTarget, title) ->
                    val clamped = co2SavedKg.coerceAtMost(kgTarget.toDouble())
                    add(
                        GamificationBadge(
                            id = "co2_$kgTarget",
                            title = title,
                            subtitle = "Save $kgTarget kg CO₂ vs petrol",
                            category = "Carbon",
                            unlocked = co2SavedKg >= kgTarget,
                            progress = (clamped / kgTarget).toFloat().coerceIn(0f, 1f),
                            progressLabel = "${co2SavedKg.roundToInt()} / $kgTarget kg",
                        ),
                    )
                }

                // Off-peak charging badge
                add(
                    GamificationBadge(
                        id = "offpeak_3",
                        title = "Night Owl",
                        subtitle = "Complete 3 off-peak charging sessions",
                        category = "Charging",
                        unlocked = offPeakSessionCount >= 3,
                        progress = (offPeakSessionCount / 3f).coerceIn(0f, 1f),
                        progressLabel = "$offPeakSessionCount / 3 sessions",
                    ),
                )
            }

            // Eco-streak badge
            add(
                GamificationBadge(
                    id = "eco_streak_3",
                    title = "Eco Streak",
                    subtitle = "3+ consecutive trips beating your average",
                    category = "Efficiency",
                    unlocked = bestStreak >= 3,
                    progress = (bestStreak / 3f).coerceIn(0f, 1f),
                    progressLabel = "$bestStreak / 3 trips",
                ),
            )

            // Service logbook badge
            add(
                GamificationBadge(
                    id = "service_1",
                    title = "Well Maintained",
                    subtitle = "Log a service record in the logbook",
                    category = "Care",
                    unlocked = serviceLogCount >= 1,
                    progress = if (serviceLogCount >= 1) 1f else 0f,
                    progressLabel = "$serviceLogCount / 1 entry",
                ),
            )

            // Tiered Fleet badges
            val fleetTiers = listOf(
                2 to "Duo Garage",
                3 to "Fleet Captain",
                5 to "Fleet Commander",
            )
            fleetTiers.forEach { (carTarget, title) ->
                add(
                    GamificationBadge(
                        id = "fleet_$carTarget",
                        title = title,
                        subtitle = "Track $carTarget cars in your garage",
                        category = "Fleet",
                        unlocked = fleetCarCount >= carTarget,
                        progress = (fleetCarCount.toFloat() / carTarget).coerceIn(0f, 1f),
                        progressLabel = "$fleetCarCount / $carTarget cars",
                    ),
                )
            }
        }

        return GamificationSummary(
            ecoScore = ecoScore,
            tierLabel = tierLabel,
            currentEcoStreak = currentStreak,
            bestEcoStreak = bestStreak,
            bestTripConsumption = bestTripConsumption,
            isElectric = isElectric,
            longestTripKm = longestTripKm,
            bestWeekConsumption = bestWeekConsumption,
            badges = badges,
        )
    }
}
