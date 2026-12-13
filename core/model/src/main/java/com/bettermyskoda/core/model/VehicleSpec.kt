package com.bettermyskoda.core.model

/**
 * Facts about the car that the public API does not expose (trim, engine code, colour,
 * dimensions, tank size). They are typed in by the owner and stored locally per VIN.
 * Every field is optional — an empty spec just means "not filled in yet".
 */
data class VehicleSpec(
    val trim: String? = null,
    val engine: String? = null,
    val colour: String? = null,
    val dimensions: String? = null,
    /** Overrides the built-in capacity for the model in the local consumption estimate. */
    val tankCapacityLitres: Double? = null,
    /** Optional fuel price per litre (or electricity price per kWh) for local cost estimates. */
    val energyPricePerUnit: Double? = null,
) {
    val isEmpty: Boolean
        get() = trim.isNullOrBlank() && engine.isNullOrBlank() && colour.isNullOrBlank() &&
            dimensions.isNullOrBlank() && tankCapacityLitres == null && energyPricePerUnit == null

    fun trimmed(): VehicleSpec = VehicleSpec(
        trim = trim?.trim()?.takeIf { it.isNotEmpty() },
        engine = engine?.trim()?.takeIf { it.isNotEmpty() },
        colour = colour?.trim()?.takeIf { it.isNotEmpty() },
        dimensions = dimensions?.trim()?.takeIf { it.isNotEmpty() },
        tankCapacityLitres = tankCapacityLitres?.takeIf { it > 0 },
        energyPricePerUnit = energyPricePerUnit?.takeIf { it > 0 },
    )
}
