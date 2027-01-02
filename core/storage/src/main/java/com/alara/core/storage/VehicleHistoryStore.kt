package com.alara.core.storage

import android.content.Context
import com.alara.core.common.AppDispatchers
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleState
import com.alara.core.model.compactConsecutiveDuplicates
import com.alara.core.model.haversineMeters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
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
 * Local odometer/fuel/SoC history per VIN. The public API has no trip or statistics
 * endpoints, so "driving data" is rebuilt from the snapshots we record on every
 * successful fetch (no extra API calls). History starts when the car is first seen.
 */
class VehicleHistoryStore(
    context: Context,
    private val dispatchers: AppDispatchers,
) {

    private val gson = Gson()
    private val file = File(context.filesDir, "vehicle_history.json")
    private val bareMapType = object : TypeToken<Map<String, List<VehicleSnapshot>>>() {}.type
    private val ioScope = CoroutineScope(SupervisorJob() + dispatchers.io)
    @Volatile private var loaded = false

    private val _history = MutableStateFlow<Map<String, List<VehicleSnapshot>>>(emptyMap())
    val history: StateFlow<Map<String, List<VehicleSnapshot>>> = _history.asStateFlow()

    init {
        ioScope.launch { ensureLoaded() }
    }

    fun forVin(vin: String): Flow<List<VehicleSnapshot>> =
        history.map { it[vin].orEmpty() }

    /** Appends a snapshot; skips writes when nothing changed within [minIntervalMs]. */
    suspend fun record(
        vin: String,
        state: VehicleState,
        nowMs: Long = System.currentTimeMillis(),
        outsideTempC: Double? = null,
    ) =
        withContext(dispatchers.io) {
            ensureLoaded()
            val engine = state.fuelStatus?.primaryEngine ?: state.fuelStatus?.secondaryEngine
            val mileage = state.odometer?.mileageInKm
            val parking = state.parkingPosition
            val acState = state.airConditioning?.state?.uppercase()
            val acActive = acState != null && acState != "OFF" && acState != "INVALID" && acState != "UNKNOWN"
            val snapshot = VehicleSnapshot(
                ts = nowMs,
                mileageKm = mileage,
                fuelPercent = engine?.fuelLevelInPercent,
                socPercent = engine?.stateOfChargeInPercent ?: state.charging?.batterySocInPercent?.toDouble(),
                rangeKm = state.fuelStatus?.totalRangeInKm
                    ?: state.charging?.batteryRangeInMeters?.let { it / 1000.0 },
                latitude = parking?.latitude,
                longitude = parking?.longitude,
                address = parking?.formattedAddress,
                acActive = acActive,
                chargeType = state.charging?.chargeType?.uppercase(),
                chargePowerKw = state.charging?.chargePowerInKw?.takeIf { it > 0.0 },
                outsideTempC = outsideTempC,
            )
            synchronized(this@VehicleHistoryStore) {
                val all = _history.value.toMutableMap()
                val list = (all[vin] ?: emptyList()).toMutableList()
                val last = list.lastOrNull()
                val movedPlace = last != null &&
                    snapshot.latitude != null && snapshot.longitude != null &&
                    (last.latitude == null || last.longitude == null ||
                        haversineMeters(last.latitude!!, last.longitude!!, snapshot.latitude!!, snapshot.longitude!!) > 150.0)
                val unchanged = !movedPlace &&
                    last != null &&
                    last.mileageKm == snapshot.mileageKm &&
                    last.fuelPercent == snapshot.fuelPercent &&
                    last.socPercent == snapshot.socPercent &&
                    nowMs - last.ts < minIntervalMs
                if (unchanged) return@withContext
                list += snapshot
                val compacted = list.compactConsecutiveDuplicates()
                val trimmed = if (compacted.size > MAX_ENTRIES_PER_VIN) {
                    compacted.takeLast(MAX_ENTRIES_PER_VIN)
                } else {
                    compacted
                }
                all[vin] = trimmed
                _history.value = all
                writeAtomically(gson.toJson(HistoryJson(all)))
            }
        }

    /** Merges [incoming] snapshots for [vin] by timestamp (used by cloud file sync). */
    suspend fun mergeSnapshots(vin: String, incoming: List<VehicleSnapshot>) =
        withContext(dispatchers.io) {
            if (incoming.isEmpty()) return@withContext
            ensureLoaded()
            synchronized(this@VehicleHistoryStore) {
                val all = _history.value.toMutableMap()
                val mergedByTs = LinkedHashMap<Long, VehicleSnapshot>()
                (all[vin] ?: emptyList()).forEach { mergedByTs[it.ts] = it }
                incoming.forEach { snap ->
                    val existing = mergedByTs[snap.ts]
                    mergedByTs[snap.ts] = if (existing == null) snap else existing.copy(
                        acActive = existing.acActive || snap.acActive,
                        chargeType = existing.chargeType ?: snap.chargeType,
                        chargePowerKw = existing.chargePowerKw ?: snap.chargePowerKw,
                    )
                }
                val sorted = mergedByTs.values.sortedBy { it.ts }.compactConsecutiveDuplicates()
                val trimmed = if (sorted.size > MAX_ENTRIES_PER_VIN) {
                    sorted.takeLast(MAX_ENTRIES_PER_VIN)
                } else {
                    sorted
                }
                all[vin] = trimmed
                _history.value = all
                writeAtomically(gson.toJson(HistoryJson(all)))
            }
        }

    /** Drops all recorded snapshots for [vin] (e.g. when a car is removed). */
    suspend fun removeVin(vin: String) =
        withContext(dispatchers.io) {
            ensureLoaded()
            synchronized(this@VehicleHistoryStore) {
                val all = _history.value.toMutableMap()
                if (all.remove(vin) != null) {
                    _history.value = all
                    writeAtomically(gson.toJson(HistoryJson(all)))
                }
            }
        }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _history.value = load()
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

    private fun load(): Map<String, List<VehicleSnapshot>> =
        runCatching {
            if (!file.exists()) return emptyMap()
            val text = file.readText()
            val wrapped = gson.fromJson(text, HistoryJson::class.java)?.vehicles
            if (wrapped != null) {
                return wrapped.filterValues { it != null }.mapValues { it.value!!.compactConsecutiveDuplicates() }
            }
            // Files written by older builds stored the bare VIN -> snapshots map.
            gson.fromJson<Map<String, List<VehicleSnapshot>>>(text, bareMapType)
                ?.filterValues { it != null }
                ?.mapValues { it.value!!.compactConsecutiveDuplicates() }
                ?: emptyMap()
        }.getOrDefault(emptyMap())

    data class HistoryJson(val vehicles: Map<String, List<VehicleSnapshot>?>?)

    private companion object {
        const val MAX_ENTRIES_PER_VIN = 4000
        const val minIntervalMs = 30 * 60 * 1000L
    }
}
