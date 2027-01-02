package com.alara.app.navigation

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class ServiceCategory(val label: String) {
    MAINTENANCE("Maintenance"),
    PROBLEM("Problem"),
    REPAIR("Repair"),
    INSPECTION("Inspection"),
    TIRES("Tires"),
}

data class ServiceEntry(
    val id: String = UUID.randomUUID().toString(),
    val vin: String,
    val category: ServiceCategory,
    val title: String,
    val notes: String? = null,
    val dateEpochMs: Long = System.currentTimeMillis(),
    val mileageKm: Long? = null,
    val dueDateEpochMs: Long? = null,
    val dueMileageKm: Long? = null,
    val cost: Double? = null,
    val resolved: Boolean = true,
    /** Tire sets only: replace after this many years from [dateEpochMs] (install date). */
    val maxAgeYears: Int? = null,
    /** Tire sets only: replace after this many km driven since [mileageKm] (install odometer). */
    val maxDistanceKm: Int? = null,
)

/** Local JSON persistence for per-vehicle maintenance, technical inspections, repairs, and problems. */
object ServiceLogStore {
    private const val FILE_NAME = "service_logs.json"

    suspend fun loadAll(context: Context): List<ServiceEntry> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val vin = obj.optString("vin").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                    val cat = runCatching {
                        ServiceCategory.valueOf(obj.optString("category", "MAINTENANCE"))
                    }.getOrDefault(ServiceCategory.MAINTENANCE)
                    add(
                        ServiceEntry(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            vin = vin,
                            category = cat,
                            title = title,
                            notes = obj.optString("notes").takeIf { it.isNotBlank() },
                            dateEpochMs = obj.optLong("dateEpochMs", System.currentTimeMillis()),
                            mileageKm = if (obj.has("mileageKm")) obj.optLong("mileageKm") else null,
                            dueDateEpochMs = if (obj.has("dueDateEpochMs")) obj.optLong("dueDateEpochMs") else null,
                            dueMileageKm = if (obj.has("dueMileageKm")) obj.optLong("dueMileageKm") else null,
                            cost = if (obj.has("cost")) obj.optDouble("cost") else null,
                            resolved = obj.optBoolean("resolved", true),
                            maxAgeYears = if (obj.has("maxAgeYears")) obj.optInt("maxAgeYears") else null,
                            maxDistanceKm = if (obj.has("maxDistanceKm")) obj.optInt("maxDistanceKm") else null,
                        ),
                    )
                }
            }.sortedByDescending { it.dateEpochMs }
        }.getOrDefault(emptyList())
    }

    suspend fun saveAll(context: Context, entries: List<ServiceEntry>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("vin", e.vin)
                    put("category", e.category.name)
                    put("title", e.title)
                    if (!e.notes.isNullOrBlank()) put("notes", e.notes)
                    put("dateEpochMs", e.dateEpochMs)
                    e.mileageKm?.let { put("mileageKm", it) }
                    e.dueDateEpochMs?.let { put("dueDateEpochMs", it) }
                    e.dueMileageKm?.let { put("dueMileageKm", it) }
                    e.cost?.let { put("cost", it) }
                    put("resolved", e.resolved)
                    e.maxAgeYears?.let { put("maxAgeYears", it) }
                    e.maxDistanceKm?.let { put("maxDistanceKm", it) }
                },
            )
        }
        val target = File(context.filesDir, FILE_NAME)
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(arr.toString())
            tmp.delete()
        }
    }
}
