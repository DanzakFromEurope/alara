package com.alara.app.data

import android.content.Context

/**
 * Local preferences for the EV Impact & Carbon Payback card in Metrics.
 *
 * - [petrolPriceOverride]: optional user-entered petrol price per liter in the current home currency.
 * - [gridMode]: `"auto"` (live Fraunhofer Energy-Charts for the car's country), `"solar"` (0 g),
 *   `"eu"` (250 g), or `"custom"` (uses [customGridCo2GPerKwh]).
 */
data class EvImpactSettings(
    val petrolPriceOverride: Double? = null,
    val gridMode: String = MODE_AUTO,
    val customGridCo2GPerKwh: Double = 250.0,
) {
    companion object {
        const val MODE_AUTO = "auto"
        const val MODE_SOLAR = "solar"
        const val MODE_EU = "eu"
        const val MODE_CUSTOM = "custom"
    }
}

object EvImpactPrefs {
    private const val PREFS = "ev_impact_prefs_v1"
    private const val KEY_PETROL_PRICE = "petrol_price_override"
    private const val KEY_GRID_MODE = "grid_mode"
    private const val KEY_CUSTOM_CO2 = "custom_grid_co2"

    fun load(context: Context): EvImpactSettings {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val priceRaw = sp.getString(KEY_PETROL_PRICE, null)?.toDoubleOrNull()
        val mode = sp.getString(KEY_GRID_MODE, EvImpactSettings.MODE_AUTO) ?: EvImpactSettings.MODE_AUTO
        val customCo2 = sp.getFloat(KEY_CUSTOM_CO2, 250f).toDouble()
        return EvImpactSettings(
            petrolPriceOverride = priceRaw?.takeIf { it > 0.0 },
            gridMode = mode,
            customGridCo2GPerKwh = customCo2,
        )
    }

    fun save(context: Context, settings: EvImpactSettings) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().apply {
            if (settings.petrolPriceOverride != null && settings.petrolPriceOverride > 0.0) {
                putString(KEY_PETROL_PRICE, settings.petrolPriceOverride.toString())
            } else {
                remove(KEY_PETROL_PRICE)
            }
            putString(KEY_GRID_MODE, settings.gridMode)
            putFloat(KEY_CUSTOM_CO2, settings.customGridCo2GPerKwh.toFloat())
            apply()
        }
    }
}
