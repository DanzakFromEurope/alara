package com.bettermyskoda.core.model

/**
 * What a VIN itself encodes. Everything else about the car comes from the API or the owner — the
 * VIN carries no paint, trim or equipment.
 */
data class VinDetails(
    /** Manufacturer from the world manufacturer identifier, e.g. `Škoda`. */
    val manufacturer: String?,
    /** Model year from the tenth character, e.g. 2021. */
    val modelYear: Int?,
    /** Assembly plant from the eleventh character, when it can be named. */
    val plant: String?,
) {
    /** One-line summary, e.g. `Škoda · model year 2021 · Mladá Boleslav`. */
    val summary: String
        get() = listOfNotNull(
            manufacturer,
            modelYear?.let { "model year $it" },
            plant,
        ).joinToString(" · ")
}

object VinValidator {

    // 17 chars, no I/O/Q per ISO 3779.
    private val VIN_REGEX = Regex("^[A-HJ-NPR-Z0-9]{17}$")

    // Year codes from 2010 (A) to 2030 (Y); I, O, Q, U and Z are never used.
    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY"

    // Only the names we are sure of: guessing a plant is worse than leaving it out.
    private val manufacturers = mapOf("TMB" to "Škoda")
    private val plants = mapOf('Y' to "Mladá Boleslav", 'D' to "Bratislava")

    fun normalize(vin: String): String = vin.trim().uppercase()

    fun isValid(vin: String): Boolean = VIN_REGEX.matches(normalize(vin))

    /**
     * Manufacturer, model year and plant for a well-formed VIN, or null when the text is not a VIN.
     * Digits in the year position mean 2001–2009, letters 2010 onwards.
     */
    fun decode(vin: String): VinDetails? {
        val normalized = normalize(vin)
        if (!isValid(normalized)) return null
        val yearCode = normalized[9]
        val yearIndex = YEAR_CODES.indexOf(yearCode)
        return VinDetails(
            manufacturer = manufacturers[normalized.take(3)],
            modelYear = when {
                yearIndex >= 0 -> 2010 + yearIndex
                yearCode in '1'..'9' -> 2000 + yearCode.digitToInt()
                else -> null
            },
            plant = plants[normalized[10]],
        )
    }

    /** Splits free-form user input (commas, semicolons, whitespace, newlines) into VIN candidates. */
    fun parseCandidates(text: String): List<String> =
        text.uppercase()
            .split(Regex("[\\s,;|]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}
