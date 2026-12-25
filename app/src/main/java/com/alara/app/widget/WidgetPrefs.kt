package com.alara.app.widget

import android.content.Context

/**
 * Local preferences for Alara home screen widgets:
 * - [loadClimateTemp] / [saveClimateTemp]: target °C used by the widget's one-tap Climate button (default 22.0 °C).
 * - [setStatus] / [activeStatus]: short-lived status banner shown in the widget footer after a quick action.
 */
object WidgetPrefs {
    private const val PREFS = "widget_prefs_v1"
    private const val KEY_CLIMATE_TEMP = "quick_climate_temp_c"
    private const val KEY_STATUS_MSG = "status_msg"
    private const val KEY_STATUS_TS = "status_ts"
    private const val STATUS_TTL_MS = 20_000L

    const val DEFAULT_CLIMATE_TEMP = 22.0

    fun loadClimateTemp(context: Context): Double {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getFloat(KEY_CLIMATE_TEMP, DEFAULT_CLIMATE_TEMP.toFloat())
            .toDouble()
        return raw.coerceIn(16.0, 28.0)
    }

    fun saveClimateTemp(context: Context, tempCelsius: Double) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_CLIMATE_TEMP, tempCelsius.coerceIn(16.0, 28.0).toFloat())
            .apply()
    }

    fun setStatus(context: Context, message: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATUS_MSG, message)
            .putLong(KEY_STATUS_TS, System.currentTimeMillis())
            .apply()
    }

    fun clearStatus(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_STATUS_MSG)
            .remove(KEY_STATUS_TS)
            .apply()
    }

    fun activeStatus(context: Context, nowMs: Long = System.currentTimeMillis()): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = prefs.getLong(KEY_STATUS_TS, 0L)
        if (ts == 0L || nowMs - ts > STATUS_TTL_MS) return null
        return prefs.getString(KEY_STATUS_MSG, null)?.takeIf { it.isNotBlank() }
    }

    fun loadVinForWidget(context: Context, appWidgetId: Int): String? {
        if (appWidgetId == android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID) return null
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("vin_$appWidgetId", null)
    }

    fun saveVinForWidget(context: Context, appWidgetId: Int, vin: String) {
        if (appWidgetId == android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("vin_$appWidgetId", vin)
            .apply()
    }
}
