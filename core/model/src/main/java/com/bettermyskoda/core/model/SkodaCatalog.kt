package com.bettermyskoda.core.model

/**
 * Model- and year-specific trim, engine, and drivetrain options for Škoda vehicles.
 * Model year is decoded from character 10 of the VIN ([VinValidator.decode]), and model
 * name comes from the verified API response.
 */
data class SkodaModelOptions(
    val trims: List<String>,
    val engines: List<String>,
    val drivetrains: List<String>,
    /** Nominal L × W × H in mm for this model & generation (overridable by the owner). */
    val dimensions: String? = null,
)

object SkodaCatalog {

    fun optionsFor(modelName: String?, modelYear: Int?): SkodaModelOptions {
        val key = modelName?.lowercase()?.filter { it.isLetterOrDigit() }.orEmpty()
        val year = modelYear ?: 2025
        return when {
            key.contains("citigo") -> citigoOptions(year)
            key.contains("octavia") -> octaviaOptions(year)
            key.contains("superb") -> superbOptions(year)
            key.contains("kodiaq") -> kodiaqOptions(year)
            key.contains("karoq") -> karoqOptions(year)
            key.contains("kamiq") -> kamiqOptions(year)
            key.contains("scala") -> scalaOptions(year)
            key.contains("fabia") -> fabiaOptions(year)
            key.contains("enyaq") -> enyaqOptions(year)
            key.contains("elroq") -> elroqOptions(year)
            key.contains("epiq") -> epiqOptions(year)
            key.contains("peaq") -> peaqOptions(year)
            else -> genericOptions(year)
        }
    }

    private fun citigoOptions(year: Int): SkodaModelOptions = if (year >= 2020) {
        SkodaModelOptions(
            trims = listOf("Ambition", "Style", "First Edition"),
            engines = listOf("Electric 61 kW (36.8 kWh)"),
            drivetrains = listOf("FWD"),
            dimensions = "3597 × 1645 × 1481 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "Monte Carlo"),
            engines = listOf("1.0 MPI 44 kW", "1.0 MPI 55 kW", "1.0 G-TEC"),
            drivetrains = listOf("FWD"),
            dimensions = "3597 × 1645 × 1478 mm",
        )
    }

    private fun octaviaOptions(year: Int): SkodaModelOptions = when {
        year >= 2024 -> SkodaModelOptions(
            trims = listOf(
                "Essence", "Selection", "Top Selection", "First Edition",
                "SE Technology", "SE L", "Select", "Style", "Sportline", "RS", "vRS", "L&K",
            ),
            engines = listOf(
                "1.4 TSI 110 kW",
                "1.5 TSI 85 kW",
                "1.5 TSI 110 kW",
                "1.5 TSI m-HEV 85 kW",
                "1.5 TSI m-HEV 110 kW",
                "2.0 TSI 150 kW",
                "2.0 TSI 180 kW (RS)",
                "2.0 TSI 195 kW (RS)",
                "2.0 TDI 85 kW",
                "2.0 TDI 110 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4698 × 1829 × 1470 mm",
        )
        year >= 2020 -> SkodaModelOptions(
            trims = listOf(
                "Active", "Ambition", "Style", "First Edition",
                "SE", "SE Technology", "SE L", "Sportline", "RS", "vRS", "Scout", "L&K",
            ),
            engines = listOf(
                "1.0 TSI 81 kW",
                "1.4 TSI 110 kW",
                "1.5 TSI 110 kW",
                "1.4 TSI iV 150 kW",
                "1.4 TSI iV 180 kW (RS)",
                "2.0 TSI 140 kW",
                "2.0 TSI 180 kW (RS)",
                "2.0 TDI 85 kW",
                "2.0 TDI 110 kW",
                "2.0 TDI 147 kW (RS)",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4689 × 1829 × 1470 mm",
        )
        else -> SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "SE", "SE L", "RS", "vRS", "Scout", "L&K"),
            engines = listOf("1.0 TSI", "1.4 TSI", "1.5 TSI", "1.8 TSI", "2.0 TSI", "1.6 TDI", "2.0 TDI"),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4670 × 1814 × 1461 mm",
        )
    }

    private fun superbOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Essence", "Selection", "Top Selection",
                "SE Technology", "SE L", "Sportline", "L&K",
            ),
            engines = listOf(
                "1.5 TSI m-HEV 110 kW",
                "1.5 TSI iV 150 kW",
                "2.0 TSI 150 kW",
                "2.0 TSI 195 kW",
                "2.0 TDI 110 kW",
                "2.0 TDI 142 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4912 × 1849 × 1481 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf(
                "Active", "Ambition", "Style",
                "SE", "SE Technology", "SE L", "Sportline", "Scout", "L&K",
            ),
            engines = listOf(
                "1.5 TSI 110 kW",
                "1.4 TSI iV 160 kW",
                "2.0 TSI 140 kW",
                "2.0 TSI 162 kW",
                "2.0 TSI 206 kW",
                "2.0 TDI 110 kW",
                "2.0 TDI 147 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4869 × 1864 × 1469 mm",
        )
    }

    private fun kodiaqOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Selection", "Top Selection", "First Edition",
                "SE", "SE L", "Select", "Style", "Sportline", "RS", "vRS",
            ),
            engines = listOf(
                "1.5 TSI m-HEV 110 kW",
                "1.5 TSI iV 150 kW",
                "2.0 TSI 140 kW",
                "2.0 TSI 150 kW",
                "2.0 TSI 195 kW (RS)",
                "2.0 TDI 110 kW",
                "2.0 TDI 142 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4758 × 1864 × 1659 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf(
                "Active", "Ambition", "Style",
                "SE", "SE Drive", "SE L", "Sportline", "Scout", "RS", "vRS", "L&K",
            ),
            engines = listOf(
                "1.4 TSI 110 kW",
                "1.5 TSI 110 kW",
                "2.0 TSI 132 kW",
                "2.0 TSI 140 kW",
                "2.0 TSI 180 kW (RS)",
                "2.0 TDI 110 kW",
                "2.0 TDI 147 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4697 × 1882 × 1681 mm",
        )
    }

    private fun karoqOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Selection", "Top Selection",
                "SE Drive", "SE L", "Select", "Style", "Sportline",
            ),
            engines = listOf(
                "1.0 TSI 85 kW",
                "1.4 TSI 110 kW",
                "1.5 TSI 110 kW",
                "2.0 TSI 140 kW",
                "2.0 TDI 85 kW",
                "2.0 TDI 110 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4390 × 1841 × 1603 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "SE", "SE L", "Sportline", "Scout"),
            engines = listOf(
                "1.0 TSI 81 kW",
                "1.4 TSI 110 kW",
                "1.5 TSI 110 kW",
                "2.0 TSI 140 kW",
                "2.0 TDI 85 kW",
                "2.0 TDI 110 kW",
            ),
            drivetrains = listOf("FWD", "4x4"),
            dimensions = "4382 × 1841 × 1603 mm",
        )
    }

    private fun kamiqOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Essence", "Selection", "Top Selection",
                "SE", "SE L", "Select", "Style", "Signature", "Monte Carlo",
            ),
            engines = listOf("1.0 TSI 70 kW", "1.0 TSI 85 kW", "1.5 TSI 110 kW"),
            drivetrains = listOf("FWD"),
            dimensions = "4241 × 1793 × 1553 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "SE", "SE L", "Signature", "Monte Carlo", "Scoutline"),
            engines = listOf("1.0 TSI 70 kW", "1.0 TSI 81 kW", "1.5 TSI 110 kW", "1.0 G-TEC"),
            drivetrains = listOf("FWD"),
            dimensions = "4241 × 1793 × 1553 mm",
        )
    }

    private fun scalaOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Essence", "Selection", "Top Selection",
                "SE", "SE L", "Select", "Style", "Signature", "Monte Carlo",
            ),
            engines = listOf("1.0 TSI 70 kW", "1.0 TSI 85 kW", "1.5 TSI 110 kW"),
            drivetrains = listOf("FWD"),
            dimensions = "4362 × 1793 × 1471 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "SE", "SE L", "Signature", "Monte Carlo"),
            engines = listOf("1.0 TSI 70 kW", "1.0 TSI 81 kW", "1.5 TSI 110 kW", "1.0 G-TEC"),
            drivetrains = listOf("FWD"),
            dimensions = "4362 × 1793 × 1471 mm",
        )
    }

    private fun fabiaOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf(
                "Essence", "Selection", "Top Selection",
                "SE Comfort", "SE L", "Colour Edition", "Select", "Monte Carlo",
            ),
            engines = listOf("1.0 MPI 59 kW", "1.0 TSI 70 kW", "1.0 TSI 85 kW", "1.5 TSI 110 kW"),
            drivetrains = listOf("FWD"),
            dimensions = "4108 × 1780 × 1459 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "SE", "SE Comfort", "SE L", "Colour Edition", "Monte Carlo"),
            engines = listOf("1.0 MPI 59 kW", "1.0 TSI 70 kW", "1.0 TSI 81 kW", "1.5 TSI 110 kW"),
            drivetrains = listOf("FWD"),
            dimensions = "4108 × 1780 × 1459 mm",
        )
    }

    private fun enyaqOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf("Selection", "Top Selection", "SE L", "Edition", "Sportline", "RS", "vRS", "L&K"),
            engines = listOf("50 (52 kWh)", "60 (58 kWh)", "85 (77 kWh)", "85x (77 kWh)", "RS (77 kWh)"),
            drivetrains = listOf("RWD", "4x4"),
            dimensions = "4649 × 1879 × 1616 mm",
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Selection", "Edition", "Founders Edition", "Sportline", "RS", "vRS"),
            engines = listOf("50 (52 kWh)", "60 (58 kWh)", "80 (77 kWh)", "80x (77 kWh)", "RS (77 kWh)"),
            drivetrains = listOf("RWD", "4x4"),
            dimensions = "4649 × 1879 × 1616 mm",
        )
    }

    private fun elroqOptions(@Suppress("UNUSED_PARAMETER") year: Int): SkodaModelOptions = SkodaModelOptions(
        trims = listOf("Essence", "Selection", "SE", "SE L", "Edition", "First Edition", "Sportline", "RS", "vRS"),
        engines = listOf("50 (52 kWh)", "60 (59 kWh)", "85 (77 kWh)", "85x (77 kWh)", "RS (77 kWh)"),
        drivetrains = listOf("RWD", "4x4"),
        dimensions = "4488 × 1884 × 1625 mm",
    )

    private fun epiqOptions(@Suppress("UNUSED_PARAMETER") year: Int): SkodaModelOptions = SkodaModelOptions(
        trims = listOf("Essence", "Selection", "First Edition", "Sportline", "Monte Carlo"),
        engines = listOf("Standard (38 kWh)", "Long Range (56 kWh)"),
        drivetrains = listOf("FWD"),
        dimensions = "4100 × 1790 × 1530 mm",
    )

    private fun peaqOptions(@Suppress("UNUSED_PARAMETER") year: Int): SkodaModelOptions = SkodaModelOptions(
        trims = listOf("Selection", "Top Selection", "First Edition", "Sportline", "L&K"),
        engines = listOf("85 (77 kWh)", "85x (77 kWh)", "89 (86 kWh)"),
        drivetrains = listOf("RWD", "4x4"),
        dimensions = "4900 × 1900 × 1700 mm",
    )

    private fun genericOptions(year: Int): SkodaModelOptions = if (year >= 2024) {
        SkodaModelOptions(
            trims = listOf("Essence", "Selection", "First Edition", "Sportline", "RS", "L&K"),
            engines = listOf("1.0 TSI", "1.5 TSI", "2.0 TSI", "2.0 TDI", "1.5 TSI iV", "Electric"),
            drivetrains = listOf("FWD", "4x4", "RWD"),
        )
    } else {
        SkodaModelOptions(
            trims = listOf("Active", "Ambition", "Style", "Sportline", "RS", "Scout", "L&K"),
            engines = listOf("1.0 TSI", "1.5 TSI", "2.0 TSI", "2.0 TDI", "1.4 TSI iV", "Electric"),
            drivetrains = listOf("FWD", "4x4", "RWD"),
        )
    }
}
