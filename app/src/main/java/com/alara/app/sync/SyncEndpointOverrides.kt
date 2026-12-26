package com.alara.app.sync

import android.content.Context
import com.alara.app.BuildConfig

/**
 * DEBUG-only overrides for cloud sync endpoints. Lets development builds point the
 * Google Drive / OneDrive backends at a local fake server (set via `adb run-as` on the
 * [PREFS_NAME] shared preferences). Release builds always ignore these values and use
 * the production endpoints.
 */
object SyncEndpointOverrides {

    const val PREFS_NAME = "sync_endpoint_overrides_v1"

    const val KEY_GDRIVE_API = "gdrive_api_base"
    const val KEY_GDRIVE_UPLOAD_API = "gdrive_upload_api_base"
    const val KEY_GDRIVE_TOKEN = "gdrive_token_url"
    const val KEY_ONEDRIVE_GRAPH = "onedrive_graph_base"
    const val KEY_ONEDRIVE_TOKEN = "onedrive_token_url"

    fun get(context: Context, key: String): String? {
        if (!BuildConfig.DEBUG) return null
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null)
            ?.takeIf { it.isNotBlank() }
    }
}
