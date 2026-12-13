package com.bettermyskoda.app.navigation

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** A user-saved favorite location on the map (e.g., Home, Work, Cottage). */
data class SavedPlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
)

/** Lightweight JSON file store for favorite map places (atomic temp-file write). */
object SavedPlacesStore {
    private const val FILE_NAME = "saved_places.json"

    suspend fun load(context: Context): List<SavedPlace> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    add(
                        SavedPlace(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            latitude = lat,
                            longitude = lon,
                            address = obj.optString("address").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(context: Context, places: List<SavedPlace>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        places.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("latitude", p.latitude)
                    put("longitude", p.longitude)
                    if (!p.address.isNullOrBlank()) put("address", p.address)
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
