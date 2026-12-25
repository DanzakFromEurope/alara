package com.alara.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.alara.app.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Native Microsoft OneDrive sync backend using OAuth 2.0 PKCE + Microsoft Graph API v1.0.
 * Stores `alara-sync.json` in a visible `Alara` folder so it can be viewed or shared with family.
 */
class OneDriveSyncBackend(
    private val context: Context,
) : SyncBackend {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    override val providerType: SyncProviderType = SyncProviderType.ONEDRIVE
    override val displayName: String = FILE_NAME
    override val locationDetail: String = "OneDrive · $FOLDER_NAME/$FILE_NAME"
    override val isLocalOnly: Boolean = false

    val isConfigured: Boolean get() = BuildConfig.ONEDRIVE_CLIENT_ID.isNotBlank()

    fun isSignedIn(): Boolean = !prefs.getString(KEY_REFRESH_TOKEN, null).isNullOrBlank() ||
        !prefs.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank()

    fun startAuth(activityContext: Context): Result<Unit> = runCatching {
        val clientId = BuildConfig.ONEDRIVE_CLIENT_ID
        require(clientId.isNotBlank()) { "OneDrive Client ID is not configured" }

        val verifier = generateRandomUrlSafe(64)
        val challenge = sha256Base64Url(verifier)
        val state = generateRandomUrlSafe(24)

        prefs.edit()
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .apply()

        val authUri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("prompt", "select_account")
            .build()

        val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(intent)
    }

    suspend fun handleAuthRedirect(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val error = uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                val desc = uri.getQueryParameter("error_description") ?: error
                error("OneDrive sign-in cancelled or denied ($desc)")
            }
            val code = uri.getQueryParameter("code")
                ?: error("Missing authorization code from Microsoft")
            val state = uri.getQueryParameter("state")
            val expectedState = prefs.getString(KEY_PENDING_STATE, null)
            val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
            require(!expectedState.isNullOrBlank() && state == expectedState && !verifier.isNullOrBlank()) {
                "OAuth state mismatch — please try connecting OneDrive again"
            }

            val body = formEncode(
                "client_id" to BuildConfig.ONEDRIVE_CLIENT_ID,
                "code" to code,
                "code_verifier" to verifier,
                "grant_type" to "authorization_code",
                "redirect_uri" to REDIRECT_URI,
                "scope" to SCOPES,
            )
            val respJson = httpRequest(
                method = "POST",
                url = TOKEN_ENDPOINT,
                contentType = "application/x-www-form-urlencoded",
                body = body,
            )
            val token = gson.fromJson(respJson, TokenResponse::class.java)
            require(!token.accessToken.isNullOrBlank()) { "Microsoft did not return an access token" }

            val expiresAt = System.currentTimeMillis() + (token.expiresIn ?: 3600L) * 1000L
            prefs.edit()
                .putString(KEY_ACCESS_TOKEN, token.accessToken)
                .putLong(KEY_EXPIRES_AT, expiresAt)
                .apply {
                    if (!token.refreshToken.isNullOrBlank()) {
                        putString(KEY_REFRESH_TOKEN, token.refreshToken)
                    }
                }
                .remove(KEY_PENDING_VERIFIER)
                .remove(KEY_PENDING_STATE)
                .apply()
        }
    }

    override suspend fun readText(): String? = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        try {
            httpRequest(method = "GET", url = FILE_CONTENT_URL, bearerToken = token)
        } catch (e: HttpException) {
            if (e.code == 404) null else throw e
        }
    }

    override suspend fun writeText(content: String) = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        httpRequest(
            method = "PUT",
            url = FILE_CONTENT_URL,
            bearerToken = token,
            contentType = "application/json; charset=UTF-8",
            body = content,
        )
        Unit
    }

    override fun disconnect() {
        prefs.edit().clear().apply()
    }

    private fun ensureAccessToken(): String {
        val cached = prefs.getString(KEY_ACCESS_TOKEN, null)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (!cached.isNullOrBlank() && System.currentTimeMillis() < expiresAt - 60_000L) {
            return cached
        }
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
            ?: error("OneDrive session expired — please reconnect")
        val body = formEncode(
            "client_id" to BuildConfig.ONEDRIVE_CLIENT_ID,
            "refresh_token" to refreshToken,
            "grant_type" to "refresh_token",
            "scope" to SCOPES,
        )
        val respJson = httpRequest(
            method = "POST",
            url = TOKEN_ENDPOINT,
            contentType = "application/x-www-form-urlencoded",
            body = body,
        )
        val token = gson.fromJson(respJson, TokenResponse::class.java)
        val newAccess = token.accessToken?.takeIf { it.isNotBlank() }
            ?: error("Could not refresh OneDrive token — please reconnect")
        val newExpiresAt = System.currentTimeMillis() + (token.expiresIn ?: 3600L) * 1000L
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, newAccess)
            .putLong(KEY_EXPIRES_AT, newExpiresAt)
            .apply {
                if (!token.refreshToken.isNullOrBlank()) {
                    putString(KEY_REFRESH_TOKEN, token.refreshToken)
                }
            }
            .apply()
        return newAccess
    }

    private fun httpRequest(
        method: String,
        url: String,
        bearerToken: String? = null,
        contentType: String? = null,
        body: String? = null,
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 20_000
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (!contentType.isNullOrBlank()) {
                setRequestProperty("Content-Type", contentType)
            }
            if (body != null) {
                doOutput = true
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw HttpException(code, "OneDrive HTTP $code: ${text.take(200)}")
        }
        return text
    }

    private fun formEncode(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private class HttpException(val code: Int, message: String) : Exception(message)

    private data class TokenResponse(
        @SerializedName("access_token") val accessToken: String? = null,
        @SerializedName("refresh_token") val refreshToken: String? = null,
        @SerializedName("expires_in") val expiresIn: Long? = null,
    )

    companion object {
        const val REDIRECT_URI = "com.alara.app://auth/onedrive"
        private const val PREFS_NAME = "onedrive_sync_v1"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_PENDING_VERIFIER = "pending_verifier"
        private const val KEY_PENDING_STATE = "pending_state"

        private const val AUTH_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
        private const val TOKEN_ENDPOINT = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        private const val SCOPES = "Files.ReadWrite offline_access"
        private const val FOLDER_NAME = "Alara"
        private const val FILE_NAME = "alara-sync.json"
        private const val FILE_CONTENT_URL =
            "https://graph.microsoft.com/v1.0/me/drive/root:/$FOLDER_NAME/$FILE_NAME:/content"
    }
}
