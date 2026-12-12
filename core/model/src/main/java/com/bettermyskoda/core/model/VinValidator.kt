package com.bettermyskoda.core.model

object VinValidator {

    // 17 chars, no I/O/Q per ISO 3779.
    private val VIN_REGEX = Regex("^[A-HJ-NPR-Z0-9]{17}$")

    fun normalize(vin: String): String = vin.trim().uppercase()

    fun isValid(vin: String): Boolean = VIN_REGEX.matches(normalize(vin))

    /** Splits free-form user input (commas, semicolons, whitespace, newlines) into VIN candidates. */
    fun parseCandidates(text: String): List<String> =
        text.uppercase()
            .split(Regex("[\\s,;|]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}
