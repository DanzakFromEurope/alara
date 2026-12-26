package com.alara.app.sync

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Generic WebDAV sync backend (Nextcloud, OwnCloud, Synology NAS, Koofr, etc.).
 * Uses standard HTTP GET/PUT with optional HTTP Basic Authentication.
 */
class WebDavSyncBackend(
    private val context: Context,
) : SyncBackend {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override val providerType: SyncProviderType = SyncProviderType.WEBDAV
    override val displayName: String
        get() = configuredUrl()?.let { Uri.parse(it).lastPathSegment }?.takeIf { it.isNotBlank() }
            ?: "alara-sync.json"

    override val locationDetail: String
        get() {
            val host = configuredUrl()?.let { runCatching { Uri.parse(it).host }.getOrNull() }
            return if (!host.isNullOrBlank()) "WebDAV · $host" else "WebDAV"
        }

    override val isLocalOnly: Boolean = false

    fun isConfigured(): Boolean = !configuredUrl().isNullOrBlank()

    fun configure(rawUrl: String, username: String, password: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "WebDAV URL must start with https:// or http://"
        }
        val normalized = when {
            trimmed.endsWith(".json", ignoreCase = true) -> trimmed
            trimmed.endsWith("/") -> "${trimmed}alara-sync.json"
            else -> "$trimmed/alara-sync.json"
        }
        prefs.edit()
            .putString(KEY_URL, normalized)
            .putString(KEY_USERNAME, username.trim())
            .putString(KEY_PASSWORD, password)
            .apply()
        return normalized
    }

    override suspend fun readText(): String? = withContext(Dispatchers.IO) {
        val url = configuredUrl() ?: error("WebDAV URL not configured")
        val conn = openConnection(url, "GET")
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        when (code) {
            in 200..299 -> text
            404 -> null
            else -> error("WebDAV GET HTTP $code: ${text.take(180)}")
        }
    }

    override suspend fun writeText(content: String) = withContext(Dispatchers.IO) {
        val url = configuredUrl() ?: error("WebDAV URL not configured")
        val conn = openConnection(url, "PUT").apply {
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
            OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(content) }
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            error("WebDAV PUT HTTP $code: ${text.take(180)}")
        }
    }

    override fun disconnect() {
        prefs.edit().clear().apply()
    }

    suspend fun readUrl(url: String, username: String, password: String): String? = withContext(Dispatchers.IO) {
        val conn = openConnectionWithCreds(url, "GET", username, password)
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        when (code) {
            in 200..299 -> text
            404 -> null
            else -> error("WebDAV GET HTTP $code: ${text.take(180)}")
        }
    }

    suspend fun writeUrl(url: String, username: String, password: String, content: String) = withContext(Dispatchers.IO) {
        val conn = openConnectionWithCreds(url, "PUT", username, password).apply {
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
            OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(content) }
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            error("WebDAV PUT HTTP $code: ${text.take(180)}")
        }
    }

    /** Writes a sibling `.json` file in the same folder as the primary WebDAV sync URL. */
    suspend fun writeSiblingFile(fileName: String, content: String) = withContext(Dispatchers.IO) {
        val base = configuredUrl() ?: error("WebDAV URL not configured")
        val folderUrl = base.substringBeforeLast('/')
        val targetUrl = "$folderUrl/$fileName"
        writeUrl(
            url = targetUrl,
            username = prefs.getString(KEY_USERNAME, "").orEmpty(),
            password = prefs.getString(KEY_PASSWORD, "").orEmpty(),
            content = content,
        )
    }

    private fun configuredUrl(): String? = prefs.getString(KEY_URL, null)?.takeIf { it.isNotBlank() }

    private fun openConnection(url: String, method: String): HttpURLConnection =
        openConnectionWithCreds(
            url = url,
            method = method,
            username = prefs.getString(KEY_USERNAME, "").orEmpty(),
            password = prefs.getString(KEY_PASSWORD, "").orEmpty(),
        )

    private fun openConnectionWithCreds(
        url: String,
        method: String,
        username: String,
        password: String,
    ): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 20_000
            if (username.isNotBlank()) {
                val creds = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                setRequestProperty("Authorization", "Basic $creds")
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "webdav_sync_v1"
        const val KEY_URL = "url"
        const val KEY_USERNAME = "username"
        const val KEY_PASSWORD = "password"
    }
}
