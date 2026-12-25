package com.alara.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri

enum class SyncProviderType(val label: String) {
    LOCAL_SAF("Local file"),
    GOOGLE_DRIVE("Google Drive"),
    ONEDRIVE("OneDrive"),
    WEBDAV("WebDAV"),
}

/**
 * Pluggable transport for CloudSyncManager.
 * Each backend is only responsible for reading/writing the raw JSON (or encrypted envelope) text.
 */
interface SyncBackend {
    val providerType: SyncProviderType
    val displayName: String
    val locationDetail: String
    val isLocalOnly: Boolean

    suspend fun readText(): String?
    suspend fun writeText(content: String)
    fun disconnect()
}

/**
 * Android Storage Access Framework (SAF) backend.
 * Kept for local file backup/export or third-party document providers.
 */
class SafSyncBackend(
    private val context: Context,
    val uri: Uri,
    override val displayName: String,
) : SyncBackend {

    override val providerType: SyncProviderType = SyncProviderType.LOCAL_SAF

    override val isLocalOnly: Boolean
        get() = uri.scheme == "file" ||
            uri.authority.isNullOrBlank() ||
            uri.authority in LOCAL_SAF_AUTHORITIES

    override val locationDetail: String
        get() = if (isLocalOnly) {
            "Local phone storage (does not auto-sync to cloud)"
        } else {
            "Document provider (${uri.authority})"
        }

    override suspend fun readText(): String? =
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }

    override suspend fun writeText(content: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: error("Cannot open sync file for writing")
    }

    override fun disconnect() {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    private companion object {
        val LOCAL_SAF_AUTHORITIES = setOf(
            "com.android.externalstorage.documents",
            "com.android.providers.downloads.documents",
            "com.android.providers.media.documents",
        )
    }
}
