package com.alara.app.sync

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Additional cloud sync file shared by another owner (family member, friend, etc.),
 * independent of the user's primary backup sync and usable across different cloud providers.
 */
data class LinkedSyncSource(
    val id: String,
    val label: String,
    val providerType: SyncProviderType,
    /**
     * Provider-specific locator:
     * - GOOGLE_DRIVE: Google Drive file ID
     * - ONEDRIVE: `remote://<driveId>/<itemId>` (from sharedWithMe) or root-relative path e.g. `Alara/alara-sync.json`
     * - WEBDAV: full https:// URL to the shared .json file
     */
    val remoteRef: String,
    val username: String = "",
    val password: String = "",
    val filePassphrase: String? = null,
    /** Determined by the file owner (`shareReadOnly == true` or no API keys). Never user-editable by viewer. */
    val isReadOnly: Boolean = true,
    val syncedVins: List<String> = emptyList(),
    val lastSyncEpochMs: Long? = null,
    val lastError: String? = null,
)

object LinkedSyncStore {
    private const val PREFS_NAME = "linked_sync_sources_v1"
    private const val KEY_LIST = "sources_json"
    private val gson = Gson()
    private val listType = object : TypeToken<List<LinkedSyncSource>>() {}.type

    fun loadAll(context: Context): List<LinkedSyncSource> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null)
            ?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        return runCatching {
            gson.fromJson<List<LinkedSyncSource>>(raw, listType).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveAll(context: Context, list: List<LinkedSyncSource>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, gson.toJson(list))
            .apply()
    }

    fun upsert(context: Context, source: LinkedSyncSource): List<LinkedSyncSource> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == source.id }
        if (idx >= 0) current[idx] = source else current += source
        saveAll(context, current)
        return current
    }

    fun remove(context: Context, id: String): List<LinkedSyncSource> {
        val next = loadAll(context).filterNot { it.id == id }
        saveAll(context, next)
        return next
    }
}
