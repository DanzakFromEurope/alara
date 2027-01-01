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
 * Native Google Drive REST API v3 sync backend using OAuth 2.0 PKCE (no Play Services SDK needed).
 * Stores `alara-sync.json` in a visible `Alara` folder so it can be viewed or shared with family.
 */
class GoogleDriveSyncBackend(
    private val context: Context,
) : SyncBackend {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    override val providerType: SyncProviderType = SyncProviderType.GOOGLE_DRIVE
    override val displayName: String = FILE_NAME
    override val locationDetail: String
        get() = if (prefs.getBoolean(KEY_IS_SHARED, false)) {
            "Google Drive · Shared file"
        } else {
            "Google Drive · $FOLDER_NAME/$FILE_NAME"
        }
    override val isLocalOnly: Boolean = false

    val isConfigured: Boolean get() = BuildConfig.GOOGLE_DRIVE_CLIENT_ID.isNotBlank()

    fun isSignedIn(): Boolean = !prefs.getString(KEY_REFRESH_TOKEN, null).isNullOrBlank() ||
        !prefs.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank()

    private fun driveApiBase(): String =
        SyncEndpointOverrides.get(context, SyncEndpointOverrides.KEY_GDRIVE_API) ?: DRIVE_API

    private fun driveUploadApiBase(): String =
        SyncEndpointOverrides.get(context, SyncEndpointOverrides.KEY_GDRIVE_UPLOAD_API) ?: DRIVE_UPLOAD_API

    private fun tokenEndpoint(): String =
        SyncEndpointOverrides.get(context, SyncEndpointOverrides.KEY_GDRIVE_TOKEN) ?: TOKEN_ENDPOINT

    fun extractFileId(linkOrId: String): String {
        val trimmed = linkOrId.trim()
        return Regex("/d/([a-zA-Z0-9_-]{10,})").find(trimmed)?.groupValues?.get(1)
            ?: Regex("[?&]id=([a-zA-Z0-9_-]{10,})").find(trimmed)?.groupValues?.get(1)
            ?: trimmed.takeIf { Regex("^[a-zA-Z0-9_-]{15,}$").matches(it) }
            ?: error("Could not find a Google Drive file ID in that link")
    }

    /** Points this Google Drive backend at a shared `alara-sync.json` via its Drive share URL or file ID. */
    fun setSharedFileFromLink(linkOrId: String): String {
        val fileId = extractFileId(linkOrId)
        prefs.edit()
            .putString(KEY_FILE_ID, fileId)
            .putBoolean(KEY_IS_SHARED, true)
            .apply()
        return fileId
    }

    /** Reads a specific Google Drive file by ID (used by linked/shared sync sources). */
    suspend fun readFileById(fileId: String): String? = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        try {
            httpRequest(method = "GET", url = "${driveApiBase()}/files/$fileId?alt=media", bearerToken = token)
        } catch (e: HttpException) {
            if (e.code == 404) null else throw e
        }
    }

    /** Overwrites a specific Google Drive file by ID (used by bidirectional linked sync sources). */
    suspend fun writeFileById(fileId: String, content: String) = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        httpRequest(
            method = "PATCH",
            url = "${driveUploadApiBase()}/files/$fileId?uploadType=media",
            bearerToken = token,
            contentType = "application/json; charset=UTF-8",
            body = content,
        )
        Unit
    }

    /**
     * Creates or updates a named JSON file inside the visible `Alara` folder (used for
     * owner-created selective car shares). Returns the Drive file ref (ID + webViewLink) so the
     * share link stays stable across syncs and can be opened/copied by the owner.
     */
    suspend fun writeNamedFileInAlaraFolder(
        fileName: String,
        existingFileId: String?,
        content: String,
    ): DriveFileRef = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        if (!existingFileId.isNullOrBlank()) {
            try {
                val respJson = httpRequest(
                    method = "PATCH",
                    url = "${driveUploadApiBase()}/files/$existingFileId?uploadType=media&fields=id,webViewLink",
                    bearerToken = token,
                    contentType = "application/json; charset=UTF-8",
                    body = content,
                )
                val updated = gson.fromJson(respJson, DriveFileRef::class.java)
                return@withContext DriveFileRef(
                    id = updated?.id ?: existingFileId,
                    webViewLink = updated?.webViewLink,
                )
            } catch (e: HttpException) {
                if (e.code != 404) throw e
            }
        }
        val folderId = findOrCreateAlaraFolder(token)
        val boundary = "alara_share_boundary_${System.currentTimeMillis()}"
        val metadata = gson.toJson(
            mapOf(
                "name" to fileName,
                "mimeType" to "application/json",
                "parents" to listOf(folderId),
            ),
        )
        val multipartBody = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata)
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(content)
            append("\r\n--$boundary--")
        }
        val createdJson = httpRequest(
            method = "POST",
            url = "${driveUploadApiBase()}/files?uploadType=multipart&fields=id,webViewLink",
            bearerToken = token,
            contentType = "multipart/related; boundary=$boundary",
            body = multipartBody,
        )
        val created = gson.fromJson(createdJson, DriveFileRef::class.java)
            ?: error("Could not create $fileName in Google Drive")
        require(!created.id.isNullOrBlank()) { "Could not create $fileName in Google Drive" }
        created
    }

    /** Launches the system browser for Google OAuth 2.0 PKCE authorization. */
    fun startAuth(activityContext: Context): Result<Unit> = runCatching {
        val clientId = BuildConfig.GOOGLE_DRIVE_CLIENT_ID
        require(clientId.isNotBlank()) { "Google Drive Client ID is not configured" }

        val verifier = generateRandomUrlSafe(64)
        val challenge = sha256Base64Url(verifier)
        val state = generateRandomUrlSafe(24)

        prefs.edit()
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .apply()

        val authUri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri())
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE_DRIVE_FILE)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build()

        val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(intent)
    }

    /** Exchanges the OAuth redirect callback URI for access + refresh tokens. */
    suspend fun handleAuthRedirect(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val error = uri.getQueryParameter("error")
            if (!error.isNullOrBlank()) {
                error("Google sign-in cancelled or denied ($error)")
            }
            val code = uri.getQueryParameter("code")
                ?: error("Missing authorization code from Google")
            val state = uri.getQueryParameter("state")
            val expectedState = prefs.getString(KEY_PENDING_STATE, null)
            val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
            require(!expectedState.isNullOrBlank() && state == expectedState && !verifier.isNullOrBlank()) {
                "OAuth state mismatch — please try connecting Google Drive again"
            }

            val body = formEncode(
                "client_id" to BuildConfig.GOOGLE_DRIVE_CLIENT_ID,
                "code" to code,
                "code_verifier" to verifier,
                "grant_type" to "authorization_code",
                "redirect_uri" to redirectUri(),
            )
            val respJson = httpRequest(
                method = "POST",
                url = tokenEndpoint(),
                contentType = "application/x-www-form-urlencoded",
                body = body,
            )
            val token = gson.fromJson(respJson, TokenResponse::class.java)
            require(!token.accessToken.isNullOrBlank()) { "Google did not return an access token" }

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
        val fileId = findSyncFileId(token) ?: return@withContext null
        val url = "${driveApiBase()}/files/$fileId?alt=media"
        try {
            httpRequest(method = "GET", url = url, bearerToken = token)
        } catch (e: HttpException) {
            if (e.code == 404) {
                prefs.edit().remove(KEY_FILE_ID).apply()
                null
            } else {
                throw e
            }
        }
    }

    override suspend fun writeText(content: String) = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val existingId = findSyncFileId(token)
        if (existingId != null) {
            try {
                httpRequest(
                    method = "PATCH",
                    url = "${driveUploadApiBase()}/files/$existingId?uploadType=media",
                    bearerToken = token,
                    contentType = "application/json; charset=UTF-8",
                    body = content,
                )
                return@withContext
            } catch (e: HttpException) {
                if (e.code != 404) throw e
                prefs.edit().remove(KEY_FILE_ID).apply()
            }
        }

        // Create Alara folder if needed, then create alara-sync.json inside it.
        val folderId = findOrCreateAlaraFolder(token)
        val boundary = "alara_sync_boundary_${System.currentTimeMillis()}"
        val metadata = gson.toJson(
            mapOf(
                "name" to FILE_NAME,
                "mimeType" to "application/json",
                "parents" to listOf(folderId),
            ),
        )
        val multipartBody = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata)
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(content)
            append("\r\n--$boundary--")
        }
        val createdJson = httpRequest(
            method = "POST",
            url = "${driveUploadApiBase()}/files?uploadType=multipart&fields=id",
            bearerToken = token,
            contentType = "multipart/related; boundary=$boundary",
            body = multipartBody,
        )
        val created = gson.fromJson(createdJson, DriveFileRef::class.java)
        if (!created?.id.isNullOrBlank()) {
            prefs.edit().putString(KEY_FILE_ID, created.id).apply()
        }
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
            ?: error("Google Drive session expired — please reconnect")
        val body = formEncode(
            "client_id" to BuildConfig.GOOGLE_DRIVE_CLIENT_ID,
            "refresh_token" to refreshToken,
            "grant_type" to "refresh_token",
        )
        val respJson = httpRequest(
            method = "POST",
            url = tokenEndpoint(),
            contentType = "application/x-www-form-urlencoded",
            body = body,
        )
        val token = gson.fromJson(respJson, TokenResponse::class.java)
        val newAccess = token.accessToken?.takeIf { it.isNotBlank() }
            ?: error("Could not refresh Google Drive token — please reconnect")
        val newExpiresAt = System.currentTimeMillis() + (token.expiresIn ?: 3600L) * 1000L
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, newAccess)
            .putLong(KEY_EXPIRES_AT, newExpiresAt)
            .apply()
        return newAccess
    }

    private fun findSyncFileId(token: String): String? {
        prefs.getString(KEY_FILE_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val q = URLEncoder.encode("name='$FILE_NAME' and trashed=false", "UTF-8")
        val url = "${driveApiBase()}/files?q=$q&spaces=drive&fields=files(id,name)&orderBy=modifiedTime%20desc&pageSize=5"
        val respJson = httpRequest(method = "GET", url = url, bearerToken = token)
        val list = gson.fromJson(respJson, DriveFileList::class.java)
        val foundId = list?.files?.firstOrNull()?.id
        if (!foundId.isNullOrBlank()) {
            prefs.edit().putString(KEY_FILE_ID, foundId).apply()
        }
        return foundId
    }

    private fun findOrCreateAlaraFolder(token: String): String {
        prefs.getString(KEY_FOLDER_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val q = URLEncoder.encode(
            "name='$FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8",
        )
        val searchUrl = "${driveApiBase()}/files?q=$q&spaces=drive&fields=files(id,name)&pageSize=5"
        val searchJson = httpRequest(method = "GET", url = searchUrl, bearerToken = token)
        val existing = gson.fromJson(searchJson, DriveFileList::class.java)?.files?.firstOrNull()?.id
        if (!existing.isNullOrBlank()) {
            prefs.edit().putString(KEY_FOLDER_ID, existing).apply()
            return existing
        }

        val createBody = gson.toJson(
            mapOf(
                "name" to FOLDER_NAME,
                "mimeType" to "application/vnd.google-apps.folder",
            ),
        )
        val createdJson = httpRequest(
            method = "POST",
            url = "${driveApiBase()}/files?fields=id",
            bearerToken = token,
            contentType = "application/json; charset=UTF-8",
            body = createBody,
        )
        val folderId = gson.fromJson(createdJson, DriveFileRef::class.java)?.id
            ?: error("Could not create Alara folder in Google Drive")
        prefs.edit().putString(KEY_FOLDER_ID, folderId).apply()
        return folderId
    }

    private fun redirectUri(): String = "${BuildConfig.GOOGLE_OAUTH_SCHEME}:/oauth2redirect"

    private fun httpRequest(
        method: String,
        url: String,
        bearerToken: String? = null,
        contentType: String? = null,
        body: String? = null,
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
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
            throw HttpException(code, "Google Drive HTTP $code: ${text.take(200)}")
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

    data class DriveFileRef(
        val id: String? = null,
        val name: String? = null,
        val webViewLink: String? = null,
    )
    private data class DriveFileList(val files: List<DriveFileRef>? = null)

    private companion object {
        const val PREFS_NAME = "gdrive_sync_v1"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_EXPIRES_AT = "expires_at_ms"
        const val KEY_FILE_ID = "file_id"
        const val KEY_IS_SHARED = "is_shared"
        const val KEY_FOLDER_ID = "folder_id"
        const val KEY_PENDING_VERIFIER = "pending_verifier"
        const val KEY_PENDING_STATE = "pending_state"

        const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        const val DRIVE_API = "https://www.googleapis.com/drive/v3"
        const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"

        const val FOLDER_NAME = "Alara"
        const val FILE_NAME = "alara-sync.json"
    }
}
