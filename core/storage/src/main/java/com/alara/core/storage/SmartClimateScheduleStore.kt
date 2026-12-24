package com.alara.core.storage

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** What a smart climate schedule starts when it fires. */
enum class ClimateActionType { AIR_CONDITIONING, AUXILIARY_HEATING, VENTILATION }

/** A saved map place, as selectable for a schedule's "parked at" condition. */
data class SavedPlaceOption(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * One automated climate run: at [hour]:[minute] on [daysOfWeek] (ISO-8601, 1 = Monday;
 * empty = one-shot, fired at the next occurrence of its time and disabled after it first
 * succeeds), start [actionType] when every configured condition holds.
 */
data class SmartClimateSchedule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val enabled: Boolean = true,
    val hour: Int = 7,
    val minute: Int = 30,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),
    val actionType: ClimateActionType = ClimateActionType.AIR_CONDITIONING,
    val targetTempCelsius: Double = 21.0,
    val durationMinutes: Int = 30,
    /** Trigger only when the outside temperature is at or below this. */
    val maxOutsideTempC: Double? = null,
    /** Trigger only when the outside temperature is at or above this. */
    val minOutsideTempC: Double? = null,
    val requiredPlaceId: String? = null,
    val requiredPlaceName: String? = null,
    val minBatteryPercent: Int? = null,
    val requirePluggedIn: Boolean = false,
    /** Last time the worker ran this schedule (any outcome); debounces repeat fires. */
    val lastTriggeredEpochMs: Long = 0L,
    val lastOutcomeSummary: String? = null,
)

/**
 * Per-VIN [SmartClimateSchedule] persistence: one JSON array per VIN under
 * `"schedules_$vin"` inside a single prefs file, plus a `"known_vins"` string set so
 * [loadAll] can enumerate every configured car.
 */
object SmartClimateScheduleStore {
    private const val PREFS_NAME = "smart_climate_schedules_v1"
    private const val KEY_KNOWN_VINS = "known_vins"
    private const val PLACES_FILE_NAME = "saved_places.json"

    /** Triggers must be at least this far in the future so a just-fired schedule never re-fires. */
    private const val MIN_TRIGGER_AHEAD_MS = 60_000L

    fun load(context: Context, vin: String): List<SmartClimateSchedule> {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("schedules_$vin", null) ?: return emptyList()
        return parseSchedules(json)
    }

    fun save(context: Context, vin: String, schedules: List<SmartClimateSchedule>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val knownVins = prefs.getStringSet(KEY_KNOWN_VINS, null)?.toMutableSet() ?: mutableSetOf()
        val editor = prefs.edit()
        if (schedules.isEmpty()) {
            editor.remove("schedules_$vin")
            knownVins.remove(vin)
        } else {
            editor.putString("schedules_$vin", schedulesToJson(schedules))
            knownVins.add(vin)
        }
        editor.putStringSet(KEY_KNOWN_VINS, knownVins).apply()
    }

    fun loadAll(context: Context): Map<String, List<SmartClimateSchedule>> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val vins = prefs.getStringSet(KEY_KNOWN_VINS, null)?.toSet() ?: emptySet()
        return vins.associateWith { vin -> load(context, vin) }
    }

    /** Records the outcome of a run: when it last fired and a user-visible summary. */
    fun updateOutcome(
        context: Context,
        vin: String,
        scheduleId: String,
        nowMs: Long,
        summary: String,
        disableAfterRun: Boolean = false,
    ) {
        val updated = load(context, vin).map { schedule ->
            if (schedule.id != scheduleId) {
                schedule
            } else {
                schedule.copy(
                    lastTriggeredEpochMs = nowMs,
                    lastOutcomeSummary = summary,
                    enabled = if (disableAfterRun) false else schedule.enabled,
                )
            }
        }
        save(context, vin, updated)
    }

    /**
     * Saved map places for the "parked at" condition. Reads the same file and JSON format
     * as SavedPlacesStore in the app module (core modules cannot depend on the app module).
     */
    fun loadSavedPlaceOptions(context: Context): List<SavedPlaceOption> {
        val file = File(context.filesDir, PLACES_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    add(
                        SavedPlaceOption(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            latitude = lat,
                            longitude = lon,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Next upcoming trigger of [schedule] in the device's default zone, at least
     * [MIN_TRIGGER_AHEAD_MS] in the future so a just-fired schedule cannot double-fire.
     * Repeating schedules fire on their days of week; a one-shot (empty
     * [SmartClimateSchedule.daysOfWeek]) fires at the next occurrence of its time and
     * stays armed until it first succeeds. Returns null when the time is invalid.
     */
    fun nextTriggerEpochMs(
        schedule: SmartClimateSchedule,
        nowMs: Long = System.currentTimeMillis(),
    ): Long? {
        if (schedule.hour !in 0..23 || schedule.minute !in 0..59) return null
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val earliestMs = nowMs + MIN_TRIGGER_AHEAD_MS
        // Today plus a full week ahead covers every weekly pattern.
        for (dayOffset in 0..7) {
            val date = today.plusDays(dayOffset.toLong())
            if (schedule.daysOfWeek.isNotEmpty() && date.dayOfWeek.value !in schedule.daysOfWeek) continue
            val candidateMs = date.atTime(schedule.hour, schedule.minute)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
            if (candidateMs >= earliestMs) return candidateMs
        }
        return null
    }

    private fun schedulesToJson(schedules: List<SmartClimateSchedule>): String {
        val array = JSONArray()
        schedules.forEach { schedule -> array.put(scheduleToJson(schedule)) }
        return array.toString()
    }

    private fun scheduleToJson(s: SmartClimateSchedule): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("enabled", s.enabled)
        put("hour", s.hour)
        put("minute", s.minute)
        put("daysOfWeek", JSONArray().apply { s.daysOfWeek.sorted().forEach { put(it) } })
        put("actionType", s.actionType.name)
        put("targetTempCelsius", s.targetTempCelsius)
        put("durationMinutes", s.durationMinutes)
        s.maxOutsideTempC?.let { put("maxOutsideTempC", it) }
        s.minOutsideTempC?.let { put("minOutsideTempC", it) }
        s.requiredPlaceId?.let { put("requiredPlaceId", it) }
        s.requiredPlaceName?.let { put("requiredPlaceName", it) }
        s.minBatteryPercent?.let { put("minBatteryPercent", it) }
        put("requirePluggedIn", s.requirePluggedIn)
        put("lastTriggeredEpochMs", s.lastTriggeredEpochMs)
        s.lastOutcomeSummary?.let { put("lastOutcomeSummary", it) }
    }

    private fun parseSchedules(json: String): List<SmartClimateSchedule> = runCatching {
        val array = JSONArray(json)
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                parseSchedule(obj)?.let { add(it) }
            }
        }
    }.getOrDefault(emptyList())

    private fun parseSchedule(obj: JSONObject): SmartClimateSchedule? = runCatching {
        SmartClimateSchedule(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = obj.optString("name").ifBlank { "Schedule" },
            enabled = obj.optBoolean("enabled", true),
            hour = obj.optInt("hour", 7).coerceIn(0, 23),
            minute = obj.optInt("minute", 30).coerceIn(0, 59),
            daysOfWeek = parseDaysOfWeek(obj.optJSONArray("daysOfWeek")),
            actionType = ClimateActionType.entries.firstOrNull { it.name == obj.optString("actionType") }
                ?: ClimateActionType.AIR_CONDITIONING,
            targetTempCelsius = obj.optDouble("targetTempCelsius", 21.0),
            durationMinutes = obj.optInt("durationMinutes", 30).coerceAtLeast(1),
            maxOutsideTempC = obj.optDouble("maxOutsideTempC", Double.NaN).takeIf { !it.isNaN() },
            minOutsideTempC = obj.optDouble("minOutsideTempC", Double.NaN).takeIf { !it.isNaN() },
            requiredPlaceId = obj.optString("requiredPlaceId").takeIf { it.isNotBlank() },
            requiredPlaceName = obj.optString("requiredPlaceName").takeIf { it.isNotBlank() },
            minBatteryPercent = obj.optInt("minBatteryPercent", -1).takeIf { it in 0..100 },
            requirePluggedIn = obj.optBoolean("requirePluggedIn", false),
            lastTriggeredEpochMs = obj.optLong("lastTriggeredEpochMs", 0L),
            lastOutcomeSummary = obj.optString("lastOutcomeSummary").takeIf { it.isNotBlank() },
        )
    }.getOrNull()

    private fun parseDaysOfWeek(array: JSONArray?): Set<Int> {
        if (array == null) return setOf(1, 2, 3, 4, 5)
        val days = mutableSetOf<Int>()
        for (i in 0 until array.length()) {
            val day = array.optInt(i, -1)
            if (day in 1..7) days += day
        }
        return days
    }
}
