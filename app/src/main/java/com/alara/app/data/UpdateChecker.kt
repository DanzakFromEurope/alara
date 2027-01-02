package com.alara.app.data

import android.content.Context
import com.alara.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update availability checks.
 *
 * - Google Play installs are handled directly in MainActivity with the Play in-app update
 *   library (flexible flow); [playUpdateDownloaded] surfaces the "restart to install" prompt.
 * - Sideloaded (GitHub APK) installs check the latest GitHub release at most once per day in
 *   the background; [visibleGithubRelease] drives the dismissible banner in Settings.
 *
 * Every entry point is failure-tolerant: update checks must never crash the app.
 */
object UpdateChecker {

    data class GithubRelease(val tag: String, val url: String)

    private const val PREFS_NAME = "update_check_v1"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_DISMISSED_TAG = "dismissed_tag"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000L
    private const val RELEASES_URL =
        "https://api.github.com/repos/DanzakFromEurope/alara/releases/latest"

    private val _githubRelease = MutableStateFlow<GithubRelease?>(null)
    private val _dismissedTag = MutableStateFlow<String?>(null)
    private val _visibleGithubRelease = MutableStateFlow<GithubRelease?>(null)

    /** Latest GitHub release newer than this build, hidden once the user dismissed that tag. */
    val visibleGithubRelease: StateFlow<GithubRelease?> = _visibleGithubRelease.asStateFlow()

    private val _playUpdateDownloaded = MutableStateFlow(false)

    /** True when a flexible Play in-app update finished downloading and awaits a restart. */
    val playUpdateDownloaded: StateFlow<Boolean> = _playUpdateDownloaded.asStateFlow()

    /** Loads the persisted dismissed tag; call once at process start. */
    fun init(context: Context) {
        _dismissedTag.value = prefs(context).getString(KEY_DISMISSED_TAG, null)
        refreshVisibleRelease()
    }

    fun onPlayUpdateDownloaded() {
        _playUpdateDownloaded.value = true
    }

    fun dismissPlayUpdatePrompt() {
        _playUpdateDownloaded.value = false
    }

    fun dismissGithubRelease(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_DISMISSED_TAG, tag).apply()
        _dismissedTag.value = tag
        refreshVisibleRelease()
    }

    /**
     * Fetches the latest GitHub release in the background at most once per day and exposes it
     * via [visibleGithubRelease] when its tag is newer than [BuildConfig.VERSION_NAME].
     */
    fun maybeCheckGithub(context: Context, scope: CoroutineScope) {
        val prefs = prefs(context)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK_MS, 0L) < CHECK_INTERVAL_MS) return
        prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
        scope.launch(Dispatchers.IO) {
            runCatching { fetchLatestRelease() }.onSuccess { release ->
                if (release != null && isNewerVersion(release.tag, BuildConfig.VERSION_NAME)) {
                    _githubRelease.value = release
                    refreshVisibleRelease()
                }
            }
        }
    }

    private fun refreshVisibleRelease() {
        val release = _githubRelease.value
        _visibleGithubRelease.value = release?.takeIf { it.tag != _dismissedTag.value }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun fetchLatestRelease(): GithubRelease? {
        val connection = URL(RELEASES_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Alara-Android")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
            val url = json.optString("html_url").takeIf { it.isNotBlank() } ?: return null
            return GithubRelease(tag = tag, url = url)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Compares dotted numeric versions. Tolerates a leading "v" ("v1.0.4") and debug suffixes
     * ("1.0.4 (abc1234)"). Returns true only when [remoteTag] is strictly newer.
     */
    internal fun isNewerVersion(remoteTag: String, localVersionName: String): Boolean {
        val remote = versionParts(remoteTag)
        val local = versionParts(localVersionName)
        for (i in 0 until maxOf(remote.size, local.size)) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun versionParts(raw: String): List<Int> =
        raw.trim()
            .substringBefore(' ')
            .removePrefix("v")
            .removePrefix("V")
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}
