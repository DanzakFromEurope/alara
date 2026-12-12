package com.bettermyskoda.core.storage

import android.content.Context
import com.bettermyskoda.core.common.AppDispatchers
import com.bettermyskoda.core.model.VehicleSpec
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Owner-entered car details per VIN (trim, engine, colour, dimensions, tank size) —
 * the public API has no technical spec sheet. Plain JSON next to the other local data.
 */
class VehicleSpecStore(
    context: Context,
    private val dispatchers: AppDispatchers,
) {

    private val gson = Gson()
    private val file = File(context.filesDir, "vehicle_specs.json")
    private val ioScope = CoroutineScope(SupervisorJob() + dispatchers.io)
    @Volatile private var loaded = false

    private val _specs = MutableStateFlow<Map<String, VehicleSpec>>(emptyMap())
    val specs: StateFlow<Map<String, VehicleSpec>> = _specs.asStateFlow()

    init {
        ioScope.launch { ensureLoaded() }
    }

    /** Empty spec when nothing has been entered yet. */
    fun forVin(vin: String): Flow<VehicleSpec> = specs.map { it[vin] ?: VehicleSpec() }

    suspend fun update(vin: String, spec: VehicleSpec) = withContext(dispatchers.io) {
        ensureLoaded()
        synchronized(this@VehicleSpecStore) {
            val all = _specs.value.toMutableMap()
            val cleaned = spec.trimmed()
            if (cleaned.isEmpty) all.remove(vin) else all[vin] = cleaned
            _specs.value = all
            writeAtomically(gson.toJson(SpecJson(all)))
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _specs.value = load()
            loaded = true
        }
    }

    private fun writeAtomically(content: String) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(file)) {
                file.writeText(content)
                tmp.delete()
            }
        }
    }

    private fun load(): Map<String, VehicleSpec> =
        runCatching {
            if (!file.exists()) return emptyMap()
            gson.fromJson(file.readText(), SpecJson::class.java)?.vehicles
                ?.filterValues { it != null }
                ?.mapValues { it.value!! }
                ?: emptyMap()
        }.getOrDefault(emptyMap())

    data class SpecJson(val vehicles: Map<String, VehicleSpec>? = null)
}
