package com.bettermyskoda.core.model

/** What a capacity figure measures: fuel tank or traction battery. */
enum class CapacityUnit {
    Litres,
    KWh,
}

/** Tank or battery size together with the unit it is measured in.
 *  For batteries ([CapacityUnit.KWh]), [value] is always the net usable capacity
 *  (which 0–100% SoC maps to) and [grossValue] optionally records the nominal/gross size.
 */
data class VehicleCapacity(
    val value: Double,
    val unit: CapacityUnit,
    val grossValue: Double? = null,
) {
    /** Short unit for labels: `l` for a tank, `kWh` for a battery. */
    val unitLabel: String get() = if (unit == CapacityUnit.KWh) "kWh" else "l"

    /** e.g. `36.8 kWh` or `50 l`. */
    val label: String
        get() {
            val number = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
            return "$number $unitLabel"
        }
}

private data class CapacityRule(
    val modelToken: String,
    val requiredTokens: List<String> = emptyList(),
    val capacity: VehicleCapacity,
)

/**
 * Built-in Škoda tank & battery capacity database by model + motorization/trim.
 * Checked most-specific first against the normalized concatenation of
 * (model name, trim, manual engine). Owners can still override any figure under
 * Car → Info (Car details).
 */
private val capacityDatabase: List<CapacityRule> = listOf(
    // --- Citigo ---
    CapacityRule("citigo", listOf("iv"), VehicleCapacity(32.3, CapacityUnit.KWh, grossValue = 36.8)),
    CapacityRule("citigoe", emptyList(), VehicleCapacity(32.3, CapacityUnit.KWh, grossValue = 36.8)),
    CapacityRule("citigo", emptyList(), VehicleCapacity(35.0, CapacityUnit.Litres)),

    // --- Octavia (IV / III) ---
    // PHEV (Octavia iV / RS iV): 40 L tank + 10.4 kWh usable (13.0 kWh gross) battery
    CapacityRule("octavia", listOf("iv"), VehicleCapacity(40.0, CapacityUnit.Litres)),
    CapacityRule("octavia", listOf("iv"), VehicleCapacity(10.4, CapacityUnit.KWh, grossValue = 13.0)),
    CapacityRule("octavia", listOf("phev"), VehicleCapacity(40.0, CapacityUnit.Litres)),
    CapacityRule("octavia", listOf("phev"), VehicleCapacity(10.4, CapacityUnit.KWh, grossValue = 13.0)),
    // 4x4 & Scout: 55 L
    CapacityRule("octavia", listOf("4x4"), VehicleCapacity(55.0, CapacityUnit.Litres)),
    CapacityRule("octavia", listOf("scout"), VehicleCapacity(55.0, CapacityUnit.Litres)),
    // RS / vRS (2.0 TSI / 2.0 TDI): 50 L
    CapacityRule("octavia", listOf("vrs"), VehicleCapacity(50.0, CapacityUnit.Litres)),
    CapacityRule("octavia", listOf("rs"), VehicleCapacity(50.0, CapacityUnit.Litres)),
    CapacityRule("octavia", listOf("20tsi"), VehicleCapacity(50.0, CapacityUnit.Litres)),
    // Standard FWD (1.0 / 1.5 TSI, 2.0 TDI): 45 L
    CapacityRule("octavia", emptyList(), VehicleCapacity(45.0, CapacityUnit.Litres)),

    // --- Superb ---
    CapacityRule("superb", listOf("iv"), VehicleCapacity(50.0, CapacityUnit.Litres)),
    CapacityRule("superb", listOf("iv"), VehicleCapacity(10.4, CapacityUnit.KWh, grossValue = 13.0)),
    CapacityRule("superb", emptyList(), VehicleCapacity(66.0, CapacityUnit.Litres)),

    // --- Kodiaq ---
    CapacityRule("kodiaq", listOf("iv"), VehicleCapacity(45.0, CapacityUnit.Litres)),
    CapacityRule("kodiaq", listOf("iv"), VehicleCapacity(19.7, CapacityUnit.KWh, grossValue = 25.7)),
    CapacityRule("kodiaq", listOf("4x4"), VehicleCapacity(58.0, CapacityUnit.Litres)),
    CapacityRule("kodiaq", listOf("rs"), VehicleCapacity(58.0, CapacityUnit.Litres)),
    CapacityRule("kodiaq", emptyList(), VehicleCapacity(55.0, CapacityUnit.Litres)),

    // --- Karoq ---
    CapacityRule("karoq", listOf("4x4"), VehicleCapacity(55.0, CapacityUnit.Litres)),
    CapacityRule("karoq", emptyList(), VehicleCapacity(50.0, CapacityUnit.Litres)),

    // --- Fabia / Scala / Kamiq ---
    CapacityRule("fabia", emptyList(), VehicleCapacity(40.0, CapacityUnit.Litres)),
    CapacityRule("scala", emptyList(), VehicleCapacity(50.0, CapacityUnit.Litres)),
    CapacityRule("kamiq", emptyList(), VehicleCapacity(50.0, CapacityUnit.Litres)),

    // --- Enyaq (usable / gross kWh) ---
    CapacityRule("enyaq", listOf("50"), VehicleCapacity(52.0, CapacityUnit.KWh, grossValue = 55.0)),
    CapacityRule("enyaq", listOf("60"), VehicleCapacity(58.0, CapacityUnit.KWh, grossValue = 62.0)),
    CapacityRule("enyaq", emptyList(), VehicleCapacity(77.0, CapacityUnit.KWh, grossValue = 82.0)),

    // --- Elroq (usable / gross kWh) ---
    CapacityRule("elroq", listOf("50"), VehicleCapacity(52.0, CapacityUnit.KWh, grossValue = 55.0)),
    CapacityRule("elroq", listOf("60"), VehicleCapacity(59.0, CapacityUnit.KWh, grossValue = 63.0)),
    CapacityRule("elroq", emptyList(), VehicleCapacity(77.0, CapacityUnit.KWh, grossValue = 82.0)),

    // --- Epiq (usable / gross kWh) ---
    CapacityRule("epiq", listOf("38"), VehicleCapacity(38.0, CapacityUnit.KWh, grossValue = 40.0)),
    CapacityRule("epiq", emptyList(), VehicleCapacity(56.0, CapacityUnit.KWh, grossValue = 58.0)),

    // --- Peaq (usable / gross kWh) ---
    CapacityRule("peaq", listOf("77"), VehicleCapacity(77.0, CapacityUnit.KWh, grossValue = 82.0)),
    CapacityRule("peaq", listOf("85"), VehicleCapacity(77.0, CapacityUnit.KWh, grossValue = 82.0)),
    CapacityRule("peaq", emptyList(), VehicleCapacity(86.0, CapacityUnit.KWh, grossValue = 91.0)),
)

/**
 * Built-in tank or battery size for a Škoda model + optional trim/engine, e.g.
 * `Octavia vRS` -> 50 l, `Octavia iV` -> 40 l / 13.0 kWh, `Enyaq 60` -> 58 kWh.
 */
fun defaultCapacityFor(
    model: String?,
    trim: String? = null,
    engine: String? = null,
    preferredUnit: CapacityUnit? = null,
): VehicleCapacity? {
    val combined = listOfNotNull(model, trim, engine)
        .joinToString(" ")
        .lowercase()
        .filter { it.isLetterOrDigit() }
    if (combined.isEmpty()) return null

    val unitFiltered = if (preferredUnit != null) {
        capacityDatabase.firstOrNull { rule ->
            rule.capacity.unit == preferredUnit &&
                combined.contains(rule.modelToken) &&
                rule.requiredTokens.all { combined.contains(it) }
        }
    } else {
        null
    }
    return (unitFiltered ?: capacityDatabase.firstOrNull { rule ->
        combined.contains(rule.modelToken) &&
            rule.requiredTokens.all { combined.contains(it) }
    })?.capacity
}

/**
 * Capacity to estimate with: the figure the owner entered when it is set, otherwise the
 * built-in default for [model] (+ optional [trim] / [engine]). Litres for a car that
 * reports a fuel level, kWh otherwise.
 */
fun resolveCapacity(
    model: String?,
    ownerValue: Double?,
    burnsFuel: Boolean,
    trim: String? = null,
    engine: String? = null,
): VehicleCapacity? {
    val unit = if (burnsFuel) CapacityUnit.Litres else CapacityUnit.KWh
    val fallback = defaultCapacityFor(model = model, trim = trim, engine = engine, preferredUnit = unit)
    val owner = ownerValue?.takeIf { it > 0.0 }
    return when {
        owner != null -> VehicleCapacity(owner, unit, grossValue = fallback?.grossValue)
        fallback != null -> VehicleCapacity(fallback.value, unit, grossValue = fallback.grossValue)
        else -> null
    }
}

/** True when an engine of the car reports a fuel level — i.e. the car burns fuel. */
val VehicleState.burnsFuel: Boolean
    get() = listOfNotNull(fuelStatus?.primaryEngine, fuelStatus?.secondaryEngine).any { engine ->
        engine.fuelLevelInPercent != null ||
            engine.engineType?.uppercase()?.contains("ELECTRIC") == false
    }
