package com.alara.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alara.core.common.AppDispatchers
import com.alara.core.model.AppCurrency
import com.alara.core.model.DistanceUnit
import com.alara.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * User/developer settings in DataStore. [apiBaseUrl] overrides the API endpoint —
 * point it at the local mock (tools/mock-api) during development, e.g.
 * `http://10.0.2.2:8080/` from the Android emulator.
 */
class SettingsStore(
    private val context: Context,
    private val dispatchers: AppDispatchers,
) {

    private val prefsFlow: Flow<Preferences> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val apiBaseUrl: Flow<String> = prefsFlow
        .map { prefs -> prefs[API_BASE_URL_KEY]?.takeIf { it.isNotBlank() } ?: DEFAULT_API_BASE_URL }
        .flowOn(dispatchers.io)

    suspend fun setApiBaseUrl(url: String) = withContext(dispatchers.io) {
        val trimmed = url.trim()
        val normalized = if (trimmed.isBlank() || (!trimmed.startsWith("https://") && !trimmed.startsWith("http://"))) {
            DEFAULT_API_BASE_URL
        } else {
            trimmed.trimEnd('/') + "/"
        }
        context.dataStore.edit { prefs ->
            if (normalized == DEFAULT_API_BASE_URL) {
                prefs.remove(API_BASE_URL_KEY)
            } else {
                prefs[API_BASE_URL_KEY] = normalized
            }
        }
    }

    /** VIN of the last vehicle screen the user opened — drives the "Car" tab. */
    val lastVehicleVin: Flow<String?> = prefsFlow
        .map { prefs -> prefs[LAST_VEHICLE_VIN_KEY]?.takeIf { it.isNotBlank() } }
        .flowOn(dispatchers.io)

    suspend fun setLastVehicleVin(vin: String) = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs[LAST_VEHICLE_VIN_KEY] = vin }
    }

    /** Forgets the last-vehicle VIN (e.g. when that car was removed). */
    suspend fun clearLastVehicleVin() = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs.remove(LAST_VEHICLE_VIN_KEY) }
    }

    /** VIN paged to on the home screen widget; null until the chevrons are used. */
    val widgetVehicleVin: Flow<String?> = prefsFlow
        .map { prefs -> prefs[WIDGET_VEHICLE_VIN_KEY]?.takeIf { it.isNotBlank() } }
        .flowOn(dispatchers.io)

    suspend fun setWidgetVehicleVin(vin: String) = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs[WIDGET_VEHICLE_VIN_KEY] = vin }
    }

    /** Forgets the widget VIN (e.g. when that car was removed). */
    suspend fun clearWidgetVehicleVin() = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs.remove(WIDGET_VEHICLE_VIN_KEY) }
    }

    /** Light/dark/system appearance choice; unknown or missing values fall back to System. */
    val themeMode: Flow<ThemeMode> = prefsFlow
        .map { prefs ->
            prefs[THEME_MODE_KEY]
                ?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
                ?: ThemeMode.System
        }
        .flowOn(dispatchers.io)

    suspend fun setThemeMode(mode: ThemeMode) = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs[THEME_MODE_KEY] = mode.name }
    }

    /** Metric (km) vs Imperial (mi) distance display preference. */
    val distanceUnit: Flow<DistanceUnit> = prefsFlow
        .map { prefs ->
            prefs[DISTANCE_UNIT_KEY]
                ?.let { stored -> DistanceUnit.entries.firstOrNull { it.name == stored } }
                ?: DistanceUnit.Metric
        }
        .flowOn(dispatchers.io)

    suspend fun setDistanceUnit(unit: DistanceUnit) = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs[DISTANCE_UNIT_KEY] = unit.name }
    }

    /** Home display currency; defaults to EUR. */
    val homeCurrency: Flow<AppCurrency> = prefsFlow
        .map { prefs -> AppCurrency.fromCode(prefs[HOME_CURRENCY_KEY]) }
        .flowOn(dispatchers.io)

    suspend fun setHomeCurrency(currency: AppCurrency) = withContext(dispatchers.io) {
        context.dataStore.edit { prefs -> prefs[HOME_CURRENCY_KEY] = currency.code }
    }

    companion object {
        const val DEFAULT_API_BASE_URL = "https://public.api.connect.skoda-auto.cz/"
        private val API_BASE_URL_KEY = stringPreferencesKey("api_base_url")
        private val LAST_VEHICLE_VIN_KEY = stringPreferencesKey("last_vehicle_vin")
        private val WIDGET_VEHICLE_VIN_KEY = stringPreferencesKey("widget_vehicle_vin")
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val DISTANCE_UNIT_KEY = stringPreferencesKey("distance_unit")
        private val HOME_CURRENCY_KEY = stringPreferencesKey("home_currency")
        private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
    }
}
