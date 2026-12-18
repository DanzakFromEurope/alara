package com.bettermyskoda.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bettermyskoda.core.common.AppDispatchers
import com.bettermyskoda.core.model.CachedVehicle
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Offline cache of the last-known vehicle states, keyed by VIN. This is what the UI
 * shows when the car is asleep or the API quota (per account key, see [AccountStore])
 * is exhausted.
 */
class VehicleCacheStore(
    private val context: Context,
    private val dispatchers: AppDispatchers,
) {

    private val gson = Gson()

    val cache: Flow<Map<String, CachedVehicle>> = context.dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> parseCache(prefs[CACHE_KEY]) }
        .flowOn(dispatchers.io)

    suspend fun put(cached: CachedVehicle) = updateCache { current ->
        current + (cached.state.vin to cached)
    }

    /** Stores [cached] only when it is newer than the currently cached state for that VIN. */
    suspend fun putIfNewer(cached: CachedVehicle) = updateCache { current ->
        val existing = current[cached.state.vin]
        if (existing == null || cached.state.fetchedAtEpochMs > existing.state.fetchedAtEpochMs) {
            current + (cached.state.vin to cached)
        } else {
            current
        }
    }

    suspend fun remove(vin: String) = updateCache { current ->
        current - vin
    }

    suspend fun clear() = withContext(dispatchers.io) {
        context.dataStore.edit { it.remove(CACHE_KEY) }
    }

    private suspend fun updateCache(transform: (Map<String, CachedVehicle>) -> Map<String, CachedVehicle>) =
        withContext(dispatchers.io) {
            context.dataStore.edit { prefs ->
                val current = parseCache(prefs[CACHE_KEY])
                val updated = transform(current)
                prefs[CACHE_KEY] = gson.toJson(CacheJson(updated))
            }
        }

    private fun parseCache(json: String?): Map<String, CachedVehicle> =
        json
            // The cache is disposable: if the schema changed between app versions
            // and the old JSON no longer parses, drop it and refetch from the API.
            ?.let { raw -> runCatching { gson.fromJson(raw, CacheJson::class.java)?.vehicles }.getOrNull() }
            ?.filterValues { it?.state != null }
            ?.mapValues { it.value!! }
            ?: emptyMap()

    private data class CacheJson(val vehicles: Map<String, CachedVehicle>?)

    private companion object {
        val CACHE_KEY = stringPreferencesKey("vehicles_cache_json")
        val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vehicle_cache")
    }
}
