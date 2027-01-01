package com.alara.app.sync

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Owner-created selective car share file (e.g. `Alara/alara-share-octavia.json`)
 * written to the user's connected cloud and kept automatically up to date on sync.
 */
data class OutgoingShare(
    val id: String,
    val label: String,
    val fileName: String,
    val vins: List<String>,
    val readOnly: Boolean = true,
    val filePassphrase: String? = null,
    val keyPassphrase: String? = null,
    /** Cached Google Drive file ID so subsequent syncs PATCH the same shared file (preserving share links!). */
    val driveFileId: String? = null,
    /** Share link (Google Drive webViewLink / OneDrive webUrl) captured on last successful sync. */
    val shareUrl: String? = null,
    val lastSyncEpochMs: Long? = null,
    val lastError: String? = null,
)

object OutgoingShareStore {
    private const val PREFS_NAME = "outgoing_shares_v1"
    private const val KEY_LIST = "shares_json"
    private val gson = Gson()
    private val listType = object : TypeToken<List<OutgoingShare>>() {}.type

    fun loadAll(context: Context): List<OutgoingShare> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null)
            ?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        return runCatching {
            gson.fromJson<List<OutgoingShare>>(raw, listType).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveAll(context: Context, list: List<OutgoingShare>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, gson.toJson(list))
            .apply()
    }

    fun upsert(context: Context, share: OutgoingShare): List<OutgoingShare> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == share.id }
        if (idx >= 0) current[idx] = share else current += share
        saveAll(context, current)
        return current
    }

    fun remove(context: Context, id: String): List<OutgoingShare> {
        val next = loadAll(context).filterNot { it.id == id }
        saveAll(context, next)
        return next
    }
}
