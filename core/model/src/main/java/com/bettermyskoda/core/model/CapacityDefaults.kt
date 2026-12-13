package com.bettermyskoda.core.model

/** What a capacity figure measures: fuel tank or traction battery. */
enum class CapacityUnit {
    Litres,
    KWh,
}

/** Tank or battery size together with the unit it is measured in. */
data class VehicleCapacity(
    val value: Double,
    val unit: CapacityUnit,
) {
    /** Short unit for labels: `l` for a tank, `kWh` for a battery. */
    val unitLabel: String get() = if (unit == CapacityUnit.KWh) "kWh" else "l"

    /** e.g. `36.8 kWh` or `45 l`. */
    val label: String
        get() {
            val number = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
            return "$number $unitLabel"
        }
}

/**
 * Nominal tank and battery sizes for the models the app is likely to meet. The public API
 * publishes neither, so these stand in until the owner enters the real figure under
 * Car → Car details. Matching is on the normalised model name, most specific entry first.
 */
private val nominalCapacities: List<Pair<String, VehicleCapacity>> = listOf(
    "citigo" to VehicleCapacity(36.8, CapacityUnit.KWh),
    // Plug-in hybrids: the tank, so the estimate comes out in l/100 km like the other cars.
    "octaviaiv" to VehicleCapacity(45.0, CapacityUnit.Litres),
    "superbiv" to VehicleCapacity(50.0, CapacityUnit.Litres),
    "octavia" to VehicleCapacity(45.0, CapacityUnit.Litres),
    "superb" to VehicleCapacity(66.0, CapacityUnit.Litres),
    "fabia" to VehicleCapacity(40.0, CapacityUnit.Litres),
    "scala" to VehicleCapacity(50.0, CapacityUnit.Litres),
    "kamiq" to VehicleCapacity(50.0, CapacityUnit.Litres),
    "karoq" to VehicleCapacity(50.0, CapacityUnit.Litres),
    "kodiaq" to VehicleCapacity(58.0, CapacityUnit.Litres),
    "elroq" to VehicleCapacity(82.0, CapacityUnit.KWh),
    "enyaq" to VehicleCapacity(82.0, CapacityUnit.KWh),
)

/** Built-in tank or battery size for a model name, e.g. `CitigoE iV`. */
fun defaultCapacityFor(model: String?): VehicleCapacity? {
    val key = model?.lowercase()?.filter { it.isLetterOrDigit() } ?: return null
    if (key.isEmpty()) return null
    return nominalCapacities.firstOrNull { (name, _) -> key.contains(name) }?.second
}

/**
 * Capacity to estimate with: the figure the owner entered when it is set, otherwise the
 * built-in default for [model]. Litres for a car that reports a fuel level, kWh otherwise.
 */
fun resolveCapacity(model: String?, ownerValue: Double?, burnsFuel: Boolean): VehicleCapacity? {
    val unit = if (burnsFuel) CapacityUnit.Litres else CapacityUnit.KWh
    val value = ownerValue?.takeIf { it > 0.0 } ?: defaultCapacityFor(model)?.value
    return value?.let { VehicleCapacity(it, unit) }
}

/** True when an engine of the car reports a fuel level — i.e. the car burns fuel. */
val VehicleState.burnsFuel: Boolean
    get() = listOfNotNull(fuelStatus?.primaryEngine, fuelStatus?.secondaryEngine).any { engine ->
        engine.fuelLevelInPercent != null ||
            engine.engineType?.uppercase()?.contains("ELECTRIC") == false
    }
