package com.alara.core.model

import kotlin.math.max

/**
 * Physics-based EV environmental & cost impact calculator.
 *
 * Uses energy equivalence (1 L petrol = 8.9 kWh chemical energy, ~28% ICE drivetrain
 * efficiency vs ~88% EV drivetrain efficiency -> ~2.83 kWh EV battery energy per
 * equivalent liter of petrol at the wheels) so savings adapt automatically to real
 * driving conditions (city/highway, winter/summer) without guessing a fixed L/100km.
 */
enum class ComparisonFuel(
    val label: String,
    val kwhPerLiter: Double,
    val iceEfficiency: Double,
    val co2KgPerLiter: Double,
    /** Real-world Euro 6 tailpipe NOx emitted per liter of fuel burned (grams). */
    val noxGPerLiter: Double,
    /** Real-world Euro 6 exhaust PM2.5 particulates emitted per liter of fuel burned (milligrams). */
    val pm25MgPerLiter: Double,
) {
    Petrol("petrol", 8.9, 0.28, 2.31, noxGPerLiter = 0.65, pm25MgPerLiter = 30.0),
    Diesel("diesel", 9.9, 0.35, 2.68, noxGPerLiter = 5.00, pm25MgPerLiter = 100.0);

    val kwhPerEquivLiter: Double
        get() = (kwhPerLiter * iceEfficiency) / EvImpactCalculator.EV_DRIVETRAIN_EFFICIENCY
}

object EvImpactCalculator {
    const val PETROL_KWH_PER_LITER = 8.9
    const val EV_DRIVETRAIN_EFFICIENCY = 0.88
    const val ICE_DRIVETRAIN_EFFICIENCY = 0.28
    const val KWH_PER_EQUIV_LITER = (PETROL_KWH_PER_LITER * ICE_DRIVETRAIN_EFFICIENCY) / EV_DRIVETRAIN_EFFICIENCY // ~2.832
    const val PETROL_CO2_KG_PER_LITER = 2.31
    const val BATTERY_MFG_CO2_KG_PER_GROSS_KWH = 85.0
    const val TREE_CO2_KG_PER_YEAR = 21.0

    /** Sensible default fuel price per liter in the user's selected currency. */
    fun defaultFuelPricePerLiter(currency: AppCurrency, fuel: ComparisonFuel = ComparisonFuel.Petrol): Double =
        when (fuel) {
            ComparisonFuel.Petrol -> defaultPetrolPricePerLiter(currency)
            ComparisonFuel.Diesel -> when (currency) {
                AppCurrency.CZK -> 36.5
                AppCurrency.EUR -> 1.62
                AppCurrency.USD -> 0.98
                AppCurrency.GBP -> 1.48
                AppCurrency.PLN -> 6.45
                AppCurrency.CHF -> 1.84
                AppCurrency.SEK -> 18.0
                AppCurrency.NOK -> 20.5
                AppCurrency.DKK -> 13.8
                AppCurrency.HUF -> 620.0
                AppCurrency.AUD -> 1.90
                AppCurrency.NZD -> 2.15
                AppCurrency.ZAR -> 21.5
            }
        }

    /** Sensible default petrol price per liter in the user's selected currency. */
    fun defaultPetrolPricePerLiter(currency: AppCurrency): Double = when (currency) {
        AppCurrency.CZK -> 37.5
        AppCurrency.EUR -> 1.68
        AppCurrency.USD -> 0.92
        AppCurrency.GBP -> 1.42
        AppCurrency.PLN -> 6.40
        AppCurrency.CHF -> 1.78
        AppCurrency.SEK -> 17.5
        AppCurrency.NOK -> 21.0
        AppCurrency.DKK -> 14.5
        AppCurrency.HUF -> 610.0
        AppCurrency.AUD -> 1.85
        AppCurrency.NZD -> 2.65
        AppCurrency.ZAR -> 22.5
    }

    /** Fallback grid CO₂ intensity (g CO₂/kWh) by 2-letter country code when live API is unavailable. */
    fun defaultGridCo2GPerKwh(countryCode: String?): Double = when (countryCode?.lowercase()) {
        "cz" -> 390.0
        "de" -> 350.0
        "at" -> 110.0
        "sk" -> 120.0
        "pl" -> 650.0
        "fr" -> 55.0
        "ch" -> 35.0
        "se" -> 35.0
        "no" -> 25.0
        "nl" -> 290.0
        "be" -> 160.0
        "it" -> 310.0
        "es" -> 180.0
        "gb", "uk" -> 200.0
        else -> 250.0 // EU average
    }

    /** Infers an Energy-Charts 2-letter country code from a formatted parking address. */
    fun inferCountryCode(formattedAddress: String?): String {
        val lower = formattedAddress?.lowercase().orEmpty()
        return when {
            "czech" in lower || "česk" in lower || "praha" in lower || "prague" in lower || "brno" in lower -> "cz"
            "slovak" in lower || "slovensk" in lower || "bratislava" in lower -> "sk"
            "germany" in lower || "deutschland" in lower -> "de"
            "austria" in lower || "österreich" in lower || "wien" in lower || "vienna" in lower -> "at"
            "poland" in lower || "polska" in lower -> "pl"
            "france" in lower -> "fr"
            "switzerland" in lower || "schweiz" in lower || "suisse" in lower -> "ch"
            "italy" in lower || "italia" in lower -> "it"
            "spain" in lower || "españa" in lower -> "es"
            "netherlands" in lower || "nederland" in lower -> "nl"
            "belgium" in lower || "belgi" in lower -> "be"
            "sweden" in lower || "sverige" in lower -> "se"
            "norway" in lower || "norge" in lower -> "no"
            "denmark" in lower || "danmark" in lower -> "dk"
            "hungary" in lower || "magyar" in lower -> "hu"
            else -> "cz"
        }
    }

    data class SessionInput(
        val kwh: Double,
        val costInHomeCurrency: Double,
        val gridCo2GPerKwh: Double,
    )

    data class ImpactSummary(
        val totalKwh: Double,
        val trackedKm: Double,
        /** Raw chemical energy equivalent (L/100 km eq., metric MPGe). */
        val rawPetrolEqLPer100Km: Double?,
        /** Real-world equivalent petrol liters needed for the same wheel energy. */
        val equivalentPetrolLiters: Double,
        val evCo2Kg: Double,
        val petrolCo2Kg: Double,
        val co2SavedKg: Double,
        val treesEquivalent: Double,
        /** Tailpipe NOx avoided (grams) compared to the selected ICE fuel. */
        val noxAvoidedG: Double,
        /** Exhaust PM2.5 particulates avoided (milligrams) compared to the selected ICE fuel. */
        val pm25AvoidedMg: Double,
        val evSpendHome: Double,
        val petrolSpendHome: Double,
        val moneySavedHome: Double,
        val avgGridCo2GPerKwh: Double,
        val carbonPayback: CarbonPayback?,
    )

    data class CarbonPayback(
        val grossBatteryKwh: Double,
        val batteryDebtKg: Double,
        val odometerKm: Int,
        val lifetimeCo2SavedKg: Double,
        val breakEvenKm: Int,
        /** 0f..1f+ progress toward paying off battery manufacturing CO₂ debt. */
        val progress: Float,
        val isPaidOff: Boolean,
        val netAheadKg: Double,
        /** Fraction of odometer assumed electric (1.0 for BEVs, <1.0 for PHEVs). */
        val electricShare: Double = 1.0,
    )

    fun compute(
        sessions: List<SessionInput>,
        trackedKm: Double,
        petrolPricePerLiter: Double,
        fallbackGridCo2GPerKwh: Double,
        odometerKm: Int?,
        grossBatteryKwh: Double?,
        fuel: ComparisonFuel = ComparisonFuel.Petrol,
        electricShare: Double = 1.0,
        /** Estimated average kWh/100km used for lifetime payback when tracked sessions are short. */
        fallbackKwhPer100Km: Double = 16.5,
    ): ImpactSummary {
        val totalKwh = sessions.sumOf { it.kwh }
        val evSpend = sessions.sumOf { it.costInHomeCurrency }
        val evCo2Kg = sessions.sumOf { (it.kwh * it.gridCo2GPerKwh) / 1000.0 }
        val avgGrid = if (totalKwh > 0.0) (evCo2Kg * 1000.0) / totalKwh else fallbackGridCo2GPerKwh

        val equivFuelLiters = totalKwh / fuel.kwhPerEquivLiter
        val fuelCo2Kg = equivFuelLiters * fuel.co2KgPerLiter
        val co2SavedKg = fuelCo2Kg - evCo2Kg
        val trees = co2SavedKg / TREE_CO2_KG_PER_YEAR
        val noxAvoidedG = equivFuelLiters * fuel.noxGPerLiter
        val pm25AvoidedMg = equivFuelLiters * fuel.pm25MgPerLiter

        val fuelSpend = equivFuelLiters * petrolPricePerLiter
        val moneySaved = fuelSpend - evSpend

        val rawEqLPer100 = if (trackedKm >= 10.0 && totalKwh > 0.0) {
            (totalKwh / fuel.kwhPerLiter) / (trackedKm / 100.0)
        } else {
            null
        }

        val payback = if (odometerKm != null && odometerKm > 0 && grossBatteryKwh != null && grossBatteryKwh > 0.0) {
            val kwhPer100 = if (trackedKm >= 50.0 && totalKwh > 0.0) {
                (totalKwh / (trackedKm / 100.0)).coerceIn(10.0, 35.0)
            } else {
                fallbackKwhPer100Km
            }
            val share = electricShare.coerceIn(0.05, 1.0)
            val debtKg = grossBatteryKwh * BATTERY_MFG_CO2_KG_PER_GROSS_KWH
            val evCo2PerKmKg = (kwhPer100 / 100.0) * (avgGrid / 1000.0)
            val fuelCo2PerKmKg = ((kwhPer100 / 100.0) / fuel.kwhPerEquivLiter) * fuel.co2KgPerLiter
            val savedPerKmKg = max(0.001, fuelCo2PerKmKg - evCo2PerKmKg) * share
            val lifetimeSavedKg = odometerKm * savedPerKmKg
            val breakEvenKm = (debtKg / savedPerKmKg).toInt()
            CarbonPayback(
                grossBatteryKwh = grossBatteryKwh,
                batteryDebtKg = debtKg,
                odometerKm = odometerKm,
                lifetimeCo2SavedKg = lifetimeSavedKg,
                breakEvenKm = breakEvenKm,
                progress = (lifetimeSavedKg / debtKg).toFloat(),
                isPaidOff = lifetimeSavedKg >= debtKg,
                netAheadKg = lifetimeSavedKg - debtKg,
                electricShare = share,
            )
        } else {
            null
        }

        return ImpactSummary(
            totalKwh = totalKwh,
            trackedKm = trackedKm,
            rawPetrolEqLPer100Km = rawEqLPer100,
            equivalentPetrolLiters = equivFuelLiters,
            evCo2Kg = evCo2Kg,
            petrolCo2Kg = fuelCo2Kg,
            co2SavedKg = co2SavedKg,
            treesEquivalent = trees,
            noxAvoidedG = noxAvoidedG,
            pm25AvoidedMg = pm25AvoidedMg,
            evSpendHome = evSpend,
            petrolSpendHome = fuelSpend,
            moneySavedHome = moneySaved,
            avgGridCo2GPerKwh = avgGrid,
            carbonPayback = payback,
        )
    }
}

/**
 * Environmental & cost impact of a pure ICE car, plus what an equivalent EV would have
 * emitted and spent for the same wheel work. The reverse of [EvImpactCalculator.ImpactSummary]:
 * tailpipe CO₂, NOx and PM2.5 actually emitted by the fuel burned, the trees needed to
 * offset that CO₂, and the grid CO₂ / home-charging cost an EV would have caused instead.
 */
data class IceImpactSummary(
    val fuelLiters: Double,
    val isDiesel: Boolean,
    /** Tailpipe CO₂ emitted by burning [fuelLiters] (kg). */
    val co2EmittedKg: Double,
    /** Trees needed for one year to offset [co2EmittedKg] (21 kg CO₂/tree/year). */
    val treesPerYearToOffset: Double,
    /** Real-world Euro 6 tailpipe NOx emitted (grams). */
    val noxEmittedGrams: Double,
    /** Real-world Euro 6 exhaust PM2.5 particulates emitted (grams). */
    val pm25EmittedGrams: Double,
    /** Grid energy an EV would have drawn for the same wheel work (kWh). */
    val evGridKwh: Double,
    /** Grid CO₂ an equivalent EV would have emitted (kg). */
    val evCo2Kg: Double,
    /** CO₂ an equivalent EV would have saved vs this car (kg, never negative). */
    val co2EvWouldSaveKg: Double,
    /** What the equivalent EV energy would cost at home. */
    val evCostHome: Double,
    /** Money an EV would have saved vs the actual fuel spend; null when fuel spend is unknown. */
    val moneyEvWouldSaveHome: Double?,
)

/**
 * Computes [IceImpactSummary] from the fuel actually burned.
 *
 * Energy equivalence: 1 L diesel = 9.9 kWh chemical at ~35% ICE drivetrain efficiency,
 * 1 L petrol = 8.9 kWh at ~28%; an EV needs that wheel work divided by 0.85 (drivetrain
 * + charging losses) from the grid.
 */
fun computeIceImpact(
    fuelLiters: Double,
    isDiesel: Boolean,
    fuelSpendHome: Double?,
    electricityPricePerKwh: Double,
    gridCo2GPerKwh: Double,
): IceImpactSummary {
    val co2EmittedKg = fuelLiters * (if (isDiesel) 2.68 else 2.31)
    val treesPerYearToOffset = co2EmittedKg / 21.0
    val noxEmittedGrams = fuelLiters * (if (isDiesel) 5.0 else 0.65)
    val pm25EmittedGrams = fuelLiters * (if (isDiesel) 0.10 else 0.03)
    val wheelKwh = fuelLiters * (if (isDiesel) 9.9 * 0.35 else 8.9 * 0.28)
    val evGridKwh = wheelKwh / 0.85
    val evCo2Kg = evGridKwh * gridCo2GPerKwh / 1000.0
    val co2EvWouldSaveKg = (co2EmittedKg - evCo2Kg).coerceAtLeast(0.0)
    val evCostHome = evGridKwh * electricityPricePerKwh
    val moneyEvWouldSaveHome = fuelSpendHome?.let { it - evCostHome }
    return IceImpactSummary(
        fuelLiters = fuelLiters,
        isDiesel = isDiesel,
        co2EmittedKg = co2EmittedKg,
        treesPerYearToOffset = treesPerYearToOffset,
        noxEmittedGrams = noxEmittedGrams,
        pm25EmittedGrams = pm25EmittedGrams,
        evGridKwh = evGridKwh,
        evCo2Kg = evCo2Kg,
        co2EvWouldSaveKg = co2EvWouldSaveKg,
        evCostHome = evCostHome,
        moneyEvWouldSaveHome = moneyEvWouldSaveHome,
    )
}
