package com.alara.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.alara.app.data.ElectricityTariffConfig
import com.alara.app.data.ElectricityTariffStore
import com.alara.app.data.DemoModeManager
import com.alara.app.data.EvImpactPrefs
import com.alara.app.data.EvImpactSettings
import com.alara.app.data.SessionCostEntry
import com.alara.app.data.SessionCostStore
import com.alara.app.navigation.SavedPlace
import com.alara.app.navigation.SavedPlacesStore
import com.alara.app.navigation.ServiceEntry
import com.alara.app.navigation.ServiceLogStore
import com.alara.core.data.CloudSyncHook
import com.alara.core.data.VehicleRepository
import com.alara.core.model.AppCurrency
import com.alara.core.model.CachedVehicle
import com.alara.core.model.DistanceUnit
import com.alara.core.model.VehicleSnapshot
import com.alara.core.model.VehicleSpec
import com.alara.core.storage.SettingsStore
import com.alara.core.storage.SmartChargeScheduleConfig
import com.alara.core.storage.SmartChargeScheduleStore
import com.alara.core.storage.SmartClimateSchedule
import com.alara.core.storage.SmartClimateScheduleStore
import com.alara.core.storage.VirtualChargeLimitConfig
import com.alara.core.storage.VirtualChargeLimitStore
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Single-file Cloud Sync via Android Storage Access Framework (SAF).
 * Works with Google Drive, OneDrive, Dropbox, Nextcloud, or local storage with zero OAuth setup.
 *
 * - Merges odometer/trip/charging history by timestamp, session costs by sessionKey, specs, and
 *   latest cached VehicleState per VIN (enabling cloud-first freshness & read-only viewer mode).
 * - Optionally stores Škoda API keys encrypted with AES-256-GCM + PBKDF2WithHmacSHA256 using an
 *   owner-chosen passphrase (never stored in plaintext).
 */
class CloudSyncManager(
    private val context: Context,
    private val repository: VehicleRepository,
    private val settingsStore: SettingsStore,
) : CloudSyncHook {

    data class SyncStatus(
        val connectedUri: String? = null,
        val displayName: String? = null,
        val providerType: SyncProviderType? = null,
        val locationDetail: String? = null,
        val isLocalOnly: Boolean = false,
        val isFileEncrypted: Boolean = false,
        val autoSync: Boolean = true,
        val lastSyncEpochMs: Long? = null,
        val lastPullEpochMs: Long? = null,
        val lastPushEpochMs: Long? = null,
        val lastMessage: String? = null,
        val lastError: String? = null,
        val hasEncryptedKeysInFile: Boolean = false,
        val isSyncing: Boolean = false,
    ) {
        val isConnected: Boolean get() = providerType != null && !connectedUri.isNullOrBlank()
    }

    data class SyncResult(
        val success: Boolean,
        val message: String,
        val needsPassphraseToImportKeys: Boolean = false,
        val needsFilePassphrase: Boolean = false,
    )

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson: Gson = GsonBuilder().create()
    private val syncMutex = Mutex()
    private val googleDriveBackend = GoogleDriveSyncBackend(context)
    private val oneDriveBackend = OneDriveSyncBackend(context)
    private val webDavBackend = WebDavSyncBackend(context)
    @Volatile private var lastPullEpochMs: Long = 0L

    val isGoogleDriveConfigured: Boolean get() = googleDriveBackend.isConfigured
    val isOneDriveConfigured: Boolean get() = oneDriveBackend.isConfigured
    val isGoogleDriveSignedIn: Boolean get() = googleDriveBackend.isSignedIn()
    val isOneDriveSignedIn: Boolean get() = oneDriveBackend.isSignedIn()

    private val _status = MutableStateFlow(loadStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val _linkedSources = MutableStateFlow(LinkedSyncStore.loadAll(context))
    val linkedSources: StateFlow<List<LinkedSyncSource>> = _linkedSources.asStateFlow()

    private val _outgoingShares = MutableStateFlow(OutgoingShareStore.loadAll(context))
    val outgoingShares: StateFlow<List<OutgoingShare>> = _outgoingShares.asStateFlow()

    fun connectUri(uri: Uri): String {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        val name = queryDisplayName(uri) ?: "alara-sync.json"
        prefs.edit()
            .putString(KEY_PROVIDER, SyncProviderType.LOCAL_SAF.name)
            .putString(KEY_URI, uri.toString())
            .putString(KEY_NAME, name)
            .remove(KEY_LAST_ERROR)
            .apply()
        _status.value = loadStatus()
        return name
    }

    fun disconnect() {
        activeBackend()?.disconnect()
        prefs.edit()
            .remove(KEY_PROVIDER)
            .remove(KEY_URI)
            .remove(KEY_NAME)
            .remove(KEY_LAST_SYNC)
            .remove(KEY_LAST_PULL)
            .remove(KEY_LAST_PUSH)
            .remove(KEY_LAST_MSG)
            .remove(KEY_LAST_ERROR)
            .remove(KEY_HAS_ENC_KEYS)
            .remove(KEY_FILE_PASSPHRASE)
            .apply()
        _status.value = loadStatus()
    }

    fun setFilePassphrase(passphrase: String?) {
        val cleaned = passphrase?.takeIf { it.isNotBlank() }
        prefs.edit().apply {
            if (cleaned != null) putString(KEY_FILE_PASSPHRASE, cleaned)
            else remove(KEY_FILE_PASSPHRASE)
        }.apply()
        _status.value = loadStatus()
    }

    fun startGoogleDriveSignIn(activityContext: Context): Result<Unit> =
        googleDriveBackend.startAuth(activityContext)

    suspend fun connectSharedGoogleDriveFile(linkOrId: String): SyncResult {
        val res = runCatching { googleDriveBackend.setSharedFileFromLink(linkOrId) }
        if (res.isFailure) {
            return SyncResult(false, res.exceptionOrNull()?.message ?: "Invalid Google Drive link")
        }
        prefs.edit().remove(KEY_LAST_ERROR).apply()
        _status.value = loadStatus()
        return syncNow()
    }

    suspend fun completeGoogleDriveAuth(redirectUri: Uri): SyncResult {
        val authRes = googleDriveBackend.handleAuthRedirect(redirectUri)
        if (authRes.isFailure) {
            val msg = authRes.exceptionOrNull()?.message ?: "Google Drive sign-in failed"
            prefs.edit().putString(KEY_LAST_ERROR, msg).putString(KEY_LAST_MSG, msg).apply()
            _status.value = loadStatus()
            return SyncResult(false, msg)
        }
        prefs.edit()
            .putString(KEY_PROVIDER, SyncProviderType.GOOGLE_DRIVE.name)
            .putString(KEY_URI, "gdrive://Alara/alara-sync.json")
            .putString(KEY_NAME, "alara-sync.json")
            .remove(KEY_LAST_ERROR)
            .apply()
        _status.value = loadStatus()
        return syncNow()
    }

    fun startOneDriveSignIn(activityContext: Context): Result<Unit> =
        oneDriveBackend.startAuth(activityContext)

    suspend fun completeOneDriveAuth(redirectUri: Uri): SyncResult {
        val authRes = oneDriveBackend.handleAuthRedirect(redirectUri)
        if (authRes.isFailure) {
            val msg = authRes.exceptionOrNull()?.message ?: "OneDrive sign-in failed"
            prefs.edit().putString(KEY_LAST_ERROR, msg).putString(KEY_LAST_MSG, msg).apply()
            _status.value = loadStatus()
            return SyncResult(false, msg)
        }
        prefs.edit()
            .putString(KEY_PROVIDER, SyncProviderType.ONEDRIVE.name)
            .putString(KEY_URI, "onedrive://Alara/alara-sync.json")
            .putString(KEY_NAME, "alara-sync.json")
            .remove(KEY_LAST_ERROR)
            .apply()
        _status.value = loadStatus()
        return syncNow()
    }

    suspend fun connectWebDav(url: String, username: String, password: String): SyncResult {
        val normalized = runCatching { webDavBackend.configure(url, username, password) }
            .getOrElse { e ->
                val msg = e.message ?: "Invalid WebDAV configuration"
                return SyncResult(false, msg)
            }
        prefs.edit()
            .putString(KEY_PROVIDER, SyncProviderType.WEBDAV.name)
            .putString(KEY_URI, normalized)
            .putString(KEY_NAME, webDavBackend.displayName)
            .remove(KEY_LAST_ERROR)
            .apply()
        _status.value = loadStatus()
        return syncNow()
    }

    suspend fun listOneDriveSharedFiles(): Result<List<OneDriveSyncBackend.SharedDriveItem>> =
        runCatching { oneDriveBackend.listSharedJsonFiles() }

    suspend fun addLinkedSource(
        label: String,
        providerType: SyncProviderType,
        rawRef: String,
        username: String = "",
        password: String = "",
        filePassphrase: String? = null,
    ): SyncResult {
        val normalizedRef = runCatching {
            when (providerType) {
                SyncProviderType.GOOGLE_DRIVE -> googleDriveBackend.extractFileId(rawRef)
                SyncProviderType.ONEDRIVE -> rawRef.trim()
                SyncProviderType.WEBDAV -> {
                    val t = rawRef.trim()
                    require(t.startsWith("http://") || t.startsWith("https://")) {
                        "WebDAV URL must start with https:// or http://"
                    }
                    when {
                        t.endsWith(".json", ignoreCase = true) -> t
                        t.endsWith("/") -> "${t}alara-sync.json"
                        else -> "$t/alara-sync.json"
                    }
                }
                SyncProviderType.LOCAL_SAF -> error("Local SAF files cannot be added as linked cloud shares")
            }
        }.getOrElse { e ->
            return SyncResult(false, e.message ?: "Invalid shared file link")
        }

        val source = LinkedSyncSource(
            id = "link_${System.currentTimeMillis()}",
            label = label.trim().ifBlank { "Shared garage" },
            providerType = providerType,
            remoteRef = normalizedRef,
            username = username.trim(),
            password = password,
            filePassphrase = filePassphrase?.takeIf { it.isNotBlank() },
            isReadOnly = true,
        )
        _linkedSources.value = LinkedSyncStore.upsert(context, source)
        return syncLinkedSource(source.id)
    }

    fun removeLinkedSource(id: String) {
        _linkedSources.value = LinkedSyncStore.remove(context, id)
    }

    /**
     * Syncs a single linked/shared source with strict isolation:
     * - Only merges vehicle state, history, specs, costs, labels, and optional encrypted keys for its VINs.
     * - Never overwrites the user's personal settings, saved places, tariffs, or other cars.
     * - Enforces owner read-only mode whenever `shareReadOnly == true` or no API keys exist for those VINs.
     */
    suspend fun syncLinkedSource(
        id: String,
        unlockFilePassphrase: String? = null,
        importKeysPassphrase: String? = null,
    ): SyncResult = withContext(Dispatchers.IO) {
        val source = LinkedSyncStore.loadAll(context).firstOrNull { it.id == id }
            ?: return@withContext SyncResult(false, "Linked source not found")

        try {
            val remoteRaw = try {
                when (source.providerType) {
                    SyncProviderType.GOOGLE_DRIVE -> googleDriveBackend.readFileById(source.remoteRef)
                    SyncProviderType.ONEDRIVE -> oneDriveBackend.readLinkedFile(source.remoteRef)
                    SyncProviderType.WEBDAV -> webDavBackend.readUrl(source.remoteRef, source.username, source.password)
                    SyncProviderType.LOCAL_SAF -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = e.message?.takeIf { it.isNotBlank() } ?: "could not reach shared file"
                return@withContext updateLinkedError(source, "Download failed: $detail")
            } ?: return@withContext updateLinkedError(source, "Shared file not found or empty")

            var activePass = source.filePassphrase
            val plainJson = run {
                val envelope = runCatching {
                    gson.fromJson(remoteRaw, EncryptedFileEnvelope::class.java)
                }.getOrNull()
                if (envelope?.alaraEncrypted == true && envelope.blob != null) {
                    val candidate = unlockFilePassphrase?.takeIf { it.isNotBlank() } ?: activePass
                    if (candidate.isNullOrBlank()) {
                        return@withContext updateLinkedError(
                            source,
                            "Shared file is password-protected",
                            needsFilePass = true,
                        )
                    }
                    val decrypted = decryptAesGcm(envelope.blob, candidate)
                        ?: return@withContext updateLinkedError(
                            source,
                            "Wrong password for shared file",
                            needsFilePass = true,
                        )
                    activePass = candidate
                    decrypted
                } else {
                    remoteRaw
                }
            }

            val remote = runCatching { gson.fromJson(plainJson, CloudSyncPayload::class.java) }.getOrNull()
                ?: return@withContext updateLinkedError(source, "Could not parse shared sync file")

            var decryptedKeys: Map<String, String> = emptyMap()
            val remoteHasKeys = remote.encryptedKeys != null
            if (remoteHasKeys && !importKeysPassphrase.isNullOrBlank()) {
                val decryptedJson = decryptAesGcm(remote.encryptedKeys!!, importKeysPassphrase)
                    ?: return@withContext updateLinkedError(source, "Wrong passphrase for shared API keys")
                decryptedKeys = runCatching {
                    gson.fromJson(decryptedJson, KeyBundleJson::class.java)?.keysByVin.orEmpty()
                }.getOrDefault(emptyMap())
            }

            // Strictly isolated merge: ONLY vehicle state, history, specs, costs, labels, and keys for VINs in this file.
            // Offline demo-mode VINs (TMBDEMO*) are always dropped so demo cars never mix
            // with real shared garages.
            val vinsInFile = (
                remote.cachedVehicles.orEmpty().keys +
                    remote.history.orEmpty().keys +
                    remote.specs.orEmpty().keys
                ).filterNot { DemoModeManager.isDemoVin(it) }

            repository.mergeCloudData(
                cachedVehicles = remote.cachedVehicles.orEmpty().filterKeys { it in vinsInFile },
                history = remote.history.orEmpty().filterKeys { it in vinsInFile },
                specs = remote.specs.orEmpty().filterKeys { it in vinsInFile },
                labelsByVin = remote.labelsByVin.orEmpty().filterKeys { it in vinsInFile },
                decryptedApiKeysByVin = decryptedKeys.filterKeys { it in vinsInFile },
            )
            remote.sessionCosts.orEmpty().filterKeys { it in vinsInFile }.forEach { (vin, entries) ->
                val local = SessionCostStore.loadForVin(context, vin)
                entries.forEach { (sessionKey, entry) ->
                    if (sessionKey !in local) {
                        SessionCostStore.saveEntry(context, vin, entry)
                    }
                }
            }

            // First sync on a fresh install: pick the first car so the Car tab loads immediately.
            autoSelectFirstCarIfNeeded()

            val ownerReadOnly = remote.shareReadOnly == true || !remoteHasKeys
            val localKeysForVins = repository.exportApiKeysByVin().filterKeys { it in vinsInFile }
            val needsKeysPass = remoteHasKeys && decryptedKeys.isEmpty() && localKeysForVins.isEmpty()

            val updated = source.copy(
                filePassphrase = activePass,
                isReadOnly = ownerReadOnly,
                syncedVins = vinsInFile,
                lastSyncEpochMs = System.currentTimeMillis(),
                lastError = null,
            )
            _linkedSources.value = LinkedSyncStore.upsert(context, updated)
            SyncResult(
                success = true,
                message = "${source.label}: synced ${vinsInFile.size} car(s)" +
                    if (ownerReadOnly) " (view only)" else "",
                needsPassphraseToImportKeys = needsKeysPass,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "could not reach shared file"
            updateLinkedError(source, "Sync failed: $detail")
        }
    }

    suspend fun syncAllLinkedSources() {
        val list = LinkedSyncStore.loadAll(context)
        list.forEach { src ->
            syncLinkedSource(src.id)
        }
    }

    private fun updateLinkedError(
        source: LinkedSyncSource,
        message: String,
        needsFilePass: Boolean = false,
    ): SyncResult {
        _linkedSources.value = LinkedSyncStore.upsert(context, source.copy(lastError = message))
        return SyncResult(false, message, needsFilePassphrase = needsFilePass)
    }

    /**
     * Returns only cars manually added by this user (has a local API key and did NOT come
     * from another owner's LinkedSyncSource). Shared-with-me cars (both view-only and
     * full-control) are never offered for re-sharing.
     */
    suspend fun availableCarsForSharing(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val accounts = repository.accounts.first()
        val cached = repository.allCachedVehicles()
        val linkedVins = LinkedSyncStore.loadAll(context).flatMap { it.syncedVins }.toSet()
        val map = LinkedHashMap<String, String>()
        accounts.forEach { acc ->
            val isCloudOnly = acc.id.startsWith("cloud_") || acc.label.endsWith(" (Cloud)")
            val isDemo = DemoModeManager.isDemoAccountId(acc.id) ||
                acc.vehicleVins.any { DemoModeManager.isDemoVin(it) }
            if (!isCloudOnly && !isDemo && repository.hasApiKey(acc.id)) {
                acc.vehicleVins.forEach { vin ->
                    if (vin !in linkedVins) {
                        map[vin] = acc.label.ifBlank { cached[vin]?.state?.name ?: vin }
                    }
                }
            }
        }
        map.entries.map { it.key to it.value }
    }

    suspend fun createOutgoingShare(
        label: String,
        vins: List<String>,
        readOnly: Boolean,
        keyPassphrase: String? = null,
        filePassphrase: String? = null,
    ): SyncResult {
        val cleanLabel = label.trim().ifBlank { "Shared cars" }
        if (vins.isEmpty()) return SyncResult(false, "Select at least one car to share")
        val slug = cleanLabel.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "cars" }
        val fileName = "alara-share-$slug.json"
        val share = OutgoingShare(
            id = "share_${System.currentTimeMillis()}",
            label = cleanLabel,
            fileName = fileName,
            vins = vins.distinct(),
            readOnly = readOnly,
            filePassphrase = filePassphrase?.takeIf { it.isNotBlank() },
            keyPassphrase = if (readOnly) null else keyPassphrase?.takeIf { it.isNotBlank() },
        )
        _outgoingShares.value = OutgoingShareStore.upsert(context, share)
        return syncOutgoingShare(share.id)
    }

    fun removeOutgoingShare(id: String) {
        _outgoingShares.value = OutgoingShareStore.remove(context, id)
    }

    suspend fun syncOutgoingShare(id: String): SyncResult = withContext(Dispatchers.IO) {
        val share = OutgoingShareStore.loadAll(context).firstOrNull { it.id == id }
            ?: return@withContext SyncResult(false, "Outgoing share not found")
        val provider = _status.value.providerType
            ?: return@withContext updateOutgoingError(share, "Connect Google Drive, OneDrive, or WebDAV first")

        try {
            // Offline demo cars are never shareable.
            val selectedVins = share.vins.filterNot { DemoModeManager.isDemoVin(it) }.toSet()
            if (selectedVins.isEmpty()) {
                return@withContext SyncResult(false, "Offline demo cars cannot be shared")
            }
            val cached = repository.allCachedVehicles().filterKeys { it in selectedVins }
            val history = repository.allHistorySnapshot().filterKeys { it in selectedVins }
            val specs = repository.allSpecs().filterKeys { it in selectedVins }
            val accounts = repository.accounts.first()
            val labels = LinkedHashMap<String, String>()
            accounts.forEach { acc ->
                acc.vehicleVins.filter { it in selectedVins }.forEach { vin ->
                    if (acc.label.isNotBlank() && !acc.label.endsWith("(Cloud)")) {
                        labels[vin] = acc.label
                    }
                }
            }
            val costs = LinkedHashMap<String, Map<String, SessionCostEntry>>()
            selectedVins.forEach { vin ->
                val map = SessionCostStore.loadForVin(context, vin)
                if (map.isNotEmpty()) costs[vin] = map
            }

            val encryptedKeysBlob = if (!share.readOnly && !share.keyPassphrase.isNullOrBlank()) {
                val keys = repository.exportApiKeysByVin().filterKeys { it in selectedVins }
                if (keys.isNotEmpty()) {
                    encryptAesGcm(gson.toJson(KeyBundleJson(keys)), share.keyPassphrase)
                } else null
            } else {
                null
            }

            val payload = CloudSyncPayload(
                schemaVersion = 2,
                updatedAtEpochMs = System.currentTimeMillis(),
                shareReadOnly = share.readOnly,
                cachedVehicles = cached,
                history = history,
                specs = specs,
                sessionCosts = costs,
                labelsByVin = labels,
                encryptedKeys = encryptedKeysBlob,
                homeCurrencyCode = settingsStore.homeCurrency.first().code,
                distanceUnitName = settingsStore.distanceUnit.first().name,
            )
            val plainJson = gson.toJson(payload)
            val wireContent = if (!share.filePassphrase.isNullOrBlank()) {
                gson.toJson(
                    EncryptedFileEnvelope(
                        alaraEncrypted = true,
                        version = 1,
                        blob = encryptAesGcm(plainJson, share.filePassphrase),
                    ),
                )
            } else {
                plainJson
            }

            var newDriveId = share.driveFileId
            var newShareUrl = share.shareUrl
            when (provider) {
                SyncProviderType.GOOGLE_DRIVE -> {
                    val ref = googleDriveBackend.writeNamedFileInAlaraFolder(
                        fileName = share.fileName,
                        existingFileId = share.driveFileId,
                        content = wireContent,
                    )
                    newDriveId = ref.id
                    if (ref.webViewLink != null) newShareUrl = ref.webViewLink
                }
                SyncProviderType.ONEDRIVE -> {
                    val webUrl = oneDriveBackend.writeNamedFileInAlaraFolder(share.fileName, wireContent)
                    if (webUrl != null) newShareUrl = webUrl
                }
                SyncProviderType.WEBDAV -> {
                    webDavBackend.writeSiblingFile(share.fileName, wireContent)
                }
                SyncProviderType.LOCAL_SAF -> {
                    return@withContext updateOutgoingError(
                        share,
                        "Connect Google Drive, OneDrive, or WebDAV to publish shared car exports",
                    )
                }
            }

            val updated = share.copy(
                driveFileId = newDriveId,
                shareUrl = newShareUrl,
                lastSyncEpochMs = System.currentTimeMillis(),
                lastError = null,
            )
            _outgoingShares.value = OutgoingShareStore.upsert(context, updated)
            SyncResult(
                true,
                "Updated Alara/${share.fileName} (${selectedVins.size} car(s), ${if (share.readOnly) "View only" else "Full control"})",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateOutgoingError(share, "Export failed: ${e.message ?: "could not upload"}")
        }
    }

    suspend fun syncAllOutgoingShares() {
        OutgoingShareStore.loadAll(context).forEach { share ->
            syncOutgoingShare(share.id)
        }
    }

    private fun updateOutgoingError(share: OutgoingShare, message: String): SyncResult {
        _outgoingShares.value = OutgoingShareStore.upsert(context, share.copy(lastError = message))
        return SyncResult(false, message)
    }

    /**
     * After a pull/merge, auto-selects the first available car when the stored last-vehicle
     * VIN is null/blank or no longer belongs to any account, so the Car tab loads immediately.
     * Demo VINs are skipped while demo mode is off so a leftover demo car never becomes the
     * selection.
     */
    private suspend fun autoSelectFirstCarIfNeeded() {
        val excluded = if (DemoModeManager.isActive(context)) {
            emptySet()
        } else {
            repository.accounts.first().flatMap { it.vehicleVins }
                .filter { DemoModeManager.isDemoVin(it) }
                .toSet()
        }
        runCatching { repository.ensureLastVehicleVin(excluded) }
    }

    private fun activeBackend(): SyncBackend? {
        val uriStr = prefs.getString(KEY_URI, null)?.takeIf { it.isNotBlank() } ?: return null
        val providerName = prefs.getString(KEY_PROVIDER, null)
        val provider = SyncProviderType.entries.firstOrNull { it.name == providerName }
            ?: SyncProviderType.LOCAL_SAF
        return when (provider) {
            SyncProviderType.LOCAL_SAF -> SafSyncBackend(
                context = context,
                uri = Uri.parse(uriStr),
                displayName = prefs.getString(KEY_NAME, null) ?: "alara-sync.json",
            )
            SyncProviderType.GOOGLE_DRIVE -> if (googleDriveBackend.isSignedIn()) googleDriveBackend else null
            SyncProviderType.ONEDRIVE -> if (oneDriveBackend.isSignedIn()) oneDriveBackend else null
            SyncProviderType.WEBDAV -> if (webDavBackend.isConfigured()) webDavBackend else null
        }
    }

    fun setAutoSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
        _status.value = loadStatus()
    }

    /**
     * Performs a full bidirectional merge-sync with the connected cloud file.
     *
     * @param exportPassphrase If non-blank, encrypts local API keys into the cloud file.
     * @param importPassphrase If non-blank, attempts to decrypt `encryptedKeys` from the cloud file.
     */
    suspend fun syncNow(
        exportPassphrase: String? = null,
        importPassphrase: String? = null,
        unlockFilePassphrase: String? = null,
    ): SyncResult = withContext(Dispatchers.IO) {
        val backend = activeBackend()
            ?: return@withContext SyncResult(false, "No cloud sync provider connected")

        syncMutex.withLock {
            _status.value = _status.value.copy(isSyncing = true)
            try {
                // 1. Read existing remote payload (if file is non-empty).
                val remoteRaw = backend.readText()
                val pullNow = System.currentTimeMillis()
                prefs.edit().putLong(KEY_LAST_PULL, pullNow).apply()

                val remotePlainJson = if (!remoteRaw.isNullOrBlank()) {
                    val envelope = runCatching {
                        gson.fromJson(remoteRaw, EncryptedFileEnvelope::class.java)
                    }.getOrNull()
                    if (envelope?.alaraEncrypted == true && envelope.blob != null) {
                        val candidatePass = unlockFilePassphrase?.takeIf { it.isNotBlank() }
                            ?: prefs.getString(KEY_FILE_PASSPHRASE, null)?.takeIf { it.isNotBlank() }
                        if (candidatePass == null) {
                            val msg = "Sync file is password-protected"
                            prefs.edit().putString(KEY_LAST_ERROR, msg).putString(KEY_LAST_MSG, msg).apply()
                            return@withLock finish(SyncResult(false, msg, needsFilePassphrase = true))
                        }
                        val decrypted = decryptAesGcm(envelope.blob, candidatePass)
                        if (decrypted == null) {
                            val msg = "Wrong file password"
                            prefs.edit().putString(KEY_LAST_ERROR, msg).putString(KEY_LAST_MSG, msg).apply()
                            return@withLock finish(SyncResult(false, msg, needsFilePassphrase = true))
                        }
                        if (!unlockFilePassphrase.isNullOrBlank()) {
                            prefs.edit().putString(KEY_FILE_PASSPHRASE, unlockFilePassphrase).apply()
                        }
                        decrypted
                    } else {
                        remoteRaw
                    }
                } else {
                    null
                }

                val remote = if (!remotePlainJson.isNullOrBlank()) {
                    runCatching { gson.fromJson(remotePlainJson, CloudSyncPayload::class.java) }.getOrNull()
                } else {
                    null
                }

                // 2. Decrypt remote API keys if requested.
                var decryptedKeys: Map<String, String> = emptyMap()
                val remoteHasKeys = remote?.encryptedKeys != null
                if (remoteHasKeys && !importPassphrase.isNullOrBlank()) {
                    val decryptedJson = decryptAesGcm(remote!!.encryptedKeys!!, importPassphrase)
                        ?: return@withLock finish(SyncResult(false, "Wrong passphrase for encrypted API keys"))
                    decryptedKeys = runCatching {
                        gson.fromJson(decryptedJson, KeyBundleJson::class.java)?.keysByVin.orEmpty()
                    }.getOrDefault(emptyMap())
                }

                // 3. Merge remote data into local stores.
                if (remote != null) {
                    repository.mergeCloudData(
                        cachedVehicles = remote.cachedVehicles.orEmpty(),
                        history = remote.history.orEmpty(),
                        specs = remote.specs.orEmpty(),
                        labelsByVin = remote.labelsByVin.orEmpty(),
                        decryptedApiKeysByVin = decryptedKeys,
                    )
                    // Merge per-session costs & calibration overrides.
                    remote.sessionCosts.orEmpty().forEach { (vin, entries) ->
                        val local = SessionCostStore.loadForVin(context, vin)
                        entries.forEach { (sessionKey, entry) ->
                            if (sessionKey !in local) {
                                SessionCostStore.saveEntry(context, vin, entry)
                            }
                        }
                    }
                    // Sync home currency & distance unit on initial connect/import (or when still default EUR).
                    val remoteCurrency = remote.homeCurrencyCode
                        ?: remote.sessionCosts.orEmpty().values.asSequence()
                            .flatMap { it.values.asSequence() }
                            .map { it.homeCurrencyCode }
                            .firstOrNull { it.isNotBlank() }
                    if (!remoteCurrency.isNullOrBlank()) {
                        val localCurrency = settingsStore.homeCurrency.first()
                        if (lastPullEpochMs == 0L || localCurrency == AppCurrency.EUR) {
                            settingsStore.setHomeCurrency(AppCurrency.fromCode(remoteCurrency))
                        }
                    }
                    remote.distanceUnitName?.let { unitName ->
                        DistanceUnit.entries.firstOrNull { it.name == unitName }?.let { unit ->
                            if (lastPullEpochMs == 0L) {
                                settingsStore.setDistanceUnit(unit)
                            }
                        }
                    }
                    // Merge Service Logbook entries by id.
                    remote.serviceLogs?.takeIf { it.isNotEmpty() }?.let { remoteLogs ->
                        val localLogs = ServiceLogStore.loadAll(context)
                        val localIds = localLogs.map { it.id }.toSet()
                        val toAdd = remoteLogs.filter { it.id !in localIds }
                        if (toAdd.isNotEmpty()) {
                            ServiceLogStore.saveAll(context, (localLogs + toAdd).sortedByDescending { it.dateEpochMs })
                        }
                    }
                    // Merge Saved Places by id.
                    remote.savedPlaces?.takeIf { it.isNotEmpty() }?.let { remotePlaces ->
                        val localPlaces = SavedPlacesStore.load(context)
                        val localIds = localPlaces.map { it.id }.toSet()
                        val toAdd = remotePlaces.filter { it.id !in localIds }
                        if (toAdd.isNotEmpty()) {
                            SavedPlacesStore.save(context, localPlaces + toAdd)
                        }
                    }
                    // Merge EV Impact prefs on initial connect/import when local is still at defaults.
                    remote.evImpactSettings?.let { remoteEv ->
                        val localEv = EvImpactPrefs.load(context)
                        if (lastPullEpochMs == 0L && localEv == EvImpactSettings()) {
                            EvImpactPrefs.save(context, remoteEv)
                        }
                    }
                    // Merge dual-tariff config on initial connect/import when local is still at defaults.
                    remote.electricityTariff?.let { remoteTariff ->
                        val localTariff = ElectricityTariffStore.load(context)
                        if (lastPullEpochMs == 0L && localTariff == ElectricityTariffConfig()) {
                            ElectricityTariffStore.save(context, remoteTariff)
                        }
                    }
                    // Merge Charge Limit presets & virtual limit configs per VIN.
                    remote.chargeLimits.orEmpty().forEach { (vin, remoteCfg) ->
                        val vclPrefs = context.getSharedPreferences("virtual_charge_limit_v1", Context.MODE_PRIVATE)
                        if (!vclPrefs.contains("presets_$vin")) {
                            VirtualChargeLimitStore.save(context, vin, remoteCfg)
                        } else {
                            val localCfg = VirtualChargeLimitStore.load(context, vin)
                            val localIds = localCfg.presets.map { it.id }.toSet()
                            val newPresets = remoteCfg.presets.filter { it.id !in localIds }
                            if (newPresets.isNotEmpty()) {
                                VirtualChargeLimitStore.save(
                                    context,
                                    vin,
                                    localCfg.copy(presets = localCfg.presets + newPresets),
                                )
                            }
                        }
                    }
                    // Merge Smart Climate Schedules per VIN by id and re-arm scheduler.
                    var addedAnySchedule = false
                    remote.smartClimateSchedules.orEmpty().forEach { (vin, remoteList) ->
                        val localList = SmartClimateScheduleStore.load(context, vin)
                        val localIds = localList.map { it.id }.toSet()
                        val toAdd = remoteList.filter { it.id !in localIds }
                        if (toAdd.isNotEmpty()) {
                            SmartClimateScheduleStore.save(context, vin, localList + toAdd)
                            addedAnySchedule = true
                        }
                    }
                    if (addedAnySchedule) {
                        SmartClimateScheduler.rescheduleAll(context)
                    }
                    // Merge Smart Charge Schedules per VIN when not configured locally.
                    val scsPrefs = context.getSharedPreferences("smart_charge_schedule_v1", Context.MODE_PRIVATE)
                    remote.smartChargeSchedules.orEmpty().forEach { (vin, remoteCfg) ->
                        if (!scsPrefs.contains("offpeak_$vin")) {
                            SmartChargeScheduleStore.save(context, vin, remoteCfg)
                        }
                    }
                    // Merge Quick Action button order per VIN when not customized locally.
                    val qaPrefs = context.getSharedPreferences("quick_actions_order_v1", Context.MODE_PRIVATE)
                    remote.quickActionOrders.orEmpty().forEach { (vin, order) ->
                        if (!qaPrefs.contains(vin) && order.isNotBlank()) {
                            qaPrefs.edit().putString(vin, order).apply()
                        }
                    }
                }

                // First sync on a fresh install: pick the first car so the Car tab loads
                // immediately instead of spinning.
                autoSelectFirstCarIfNeeded()

                // 4. Build merged payload to write back, strictly excluding foreign LinkedSyncSource
                //    cars so someone else's shared cars never leak into your primary backup.
                val localAccounts = repository.accounts.first()
                val linkedVins = LinkedSyncStore.loadAll(context).flatMap { it.syncedVins }.toSet()
                val cloudOnlyVins = localAccounts
                    .filter { it.id.startsWith("cloud_") || it.label.endsWith(" (Cloud)") }
                    .flatMap { it.vehicleVins }
                    .toSet()
                val primaryRemoteVins = remote?.cachedVehicles?.keys.orEmpty()
                // Offline demo-mode cars (TMBDEMO*) never leak into the primary cloud backup.
                val demoVins = localAccounts
                    .flatMap { it.vehicleVins }
                    .filter { DemoModeManager.isDemoVin(it) }
                    .toSet()
                val excludedVins = SyncIsolation.excludedFromPrimaryPush(
                    linkedVins = linkedVins,
                    cloudOnlyVins = cloudOnlyVins,
                    primaryRemoteVins = primaryRemoteVins,
                    demoVins = demoVins,
                )

                val localCached = repository.allCachedVehicles().filterKeys { it !in excludedVins }
                val localHistory = repository.allHistorySnapshot().filterKeys { it !in excludedVins }
                val localSpecs = repository.allSpecs().filterKeys { it !in excludedVins }
                val labelsByVin = LinkedHashMap<String, String>()
                remote?.labelsByVin?.forEach { (vin, lbl) ->
                    if (vin !in excludedVins) labelsByVin[vin] = lbl
                }
                localAccounts.forEach { acc ->
                    acc.vehicleVins.forEach { vin ->
                        if (vin !in excludedVins && acc.label.isNotBlank() && !acc.label.endsWith("(Cloud)")) {
                            labelsByVin[vin] = acc.label
                        }
                    }
                }
                val allVins = (localCached.keys + localHistory.keys + localSpecs.keys + remote?.sessionCosts?.keys.orEmpty())
                    .filterNot { it in excludedVins }
                    .toSet()
                val allSessionCosts = LinkedHashMap<String, Map<String, SessionCostEntry>>()
                allVins.forEach { vin ->
                    val map = SessionCostStore.loadForVin(context, vin)
                    if (map.isNotEmpty()) allSessionCosts[vin] = map
                }
                val allChargeLimits = LinkedHashMap<String, VirtualChargeLimitConfig>()
                allVins.forEach { vin ->
                    allChargeLimits[vin] = VirtualChargeLimitStore.load(context, vin)
                }
                val allServiceLogs = ServiceLogStore.loadAll(context)
                    .filterNot { DemoModeManager.isDemoVin(it.vin) }
                val allSavedPlaces = SavedPlacesStore.load(context)
                val allEvImpact = EvImpactPrefs.load(context)
                val localTariff = ElectricityTariffStore.load(context)
                val allClimateSchedules = SmartClimateScheduleStore.loadAll(context)
                    .filterKeys { it !in excludedVins }
                val allChargeSchedules = SmartChargeScheduleStore.loadAll(context)
                    .filterKeys { it !in excludedVins }
                val allQuickActionOrders = context
                    .getSharedPreferences("quick_actions_order_v1", Context.MODE_PRIVATE)
                    .all
                    .mapNotNull { (k, v) ->
                        if (k in excludedVins) null
                        else (v as? String)?.takeIf { it.isNotBlank() }?.let { k to it }
                    }
                    .toMap()

                val encryptedKeysBlob = when {
                    !exportPassphrase.isNullOrBlank() -> {
                        val keys = repository.exportApiKeysByVin().filterKeys { it !in excludedVins }
                        if (keys.isNotEmpty()) {
                            encryptAesGcm(gson.toJson(KeyBundleJson(keys)), exportPassphrase)
                        } else {
                            remote?.encryptedKeys
                        }
                    }
                    else -> remote?.encryptedKeys
                }

                val merged = CloudSyncPayload(
                    schemaVersion = 2,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    cachedVehicles = localCached,
                    history = localHistory,
                    specs = localSpecs,
                    sessionCosts = allSessionCosts,
                    labelsByVin = labelsByVin,
                    encryptedKeys = encryptedKeysBlob,
                    homeCurrencyCode = settingsStore.homeCurrency.first().code,
                    distanceUnitName = settingsStore.distanceUnit.first().name,
                    serviceLogs = allServiceLogs.takeIf { it.isNotEmpty() },
                    savedPlaces = allSavedPlaces.takeIf { it.isNotEmpty() },
                    evImpactSettings = allEvImpact,
                    electricityTariff = localTariff.takeIf {
                        it.enabled || it.peakPricePerKwh != null || it.offPeakPricePerKwh != null
                    },
                    chargeLimits = allChargeLimits.takeIf { it.isNotEmpty() },
                    smartChargeSchedules = allChargeSchedules.takeIf { it.isNotEmpty() },
                    smartClimateSchedules = allClimateSchedules.takeIf { it.isNotEmpty() },
                    quickActionOrders = allQuickActionOrders.takeIf { it.isNotEmpty() },
                )

                val plainJson = gson.toJson(merged)
                val filePass = prefs.getString(KEY_FILE_PASSPHRASE, null)?.takeIf { it.isNotBlank() }
                val wireContent = if (filePass != null) {
                    gson.toJson(
                        EncryptedFileEnvelope(
                            alaraEncrypted = true,
                            version = 1,
                            blob = encryptAesGcm(plainJson, filePass),
                        ),
                    )
                } else {
                    plainJson
                }

                backend.writeText(wireContent)
                val now = System.currentTimeMillis()
                lastPullEpochMs = now
                val localKeysCount = repository.exportApiKeysByVin().size
                val needsPass = remoteHasKeys && decryptedKeys.isEmpty() && localKeysCount == 0
                val msg = buildString {
                    append("Synced ${localCached.size} car(s)")
                    if (filePass != null) append(" · encrypted")
                    if (decryptedKeys.isNotEmpty()) append(" · imported ${decryptedKeys.size} key(s)")
                    else if (!exportPassphrase.isNullOrBlank() && encryptedKeysBlob != null) append(" · keys encrypted")
                }
                prefs.edit()
                    .putLong(KEY_LAST_SYNC, now)
                    .putLong(KEY_LAST_PUSH, now)
                    .putString(KEY_LAST_MSG, msg)
                    .remove(KEY_LAST_ERROR)
                    .putBoolean(KEY_HAS_ENC_KEYS, encryptedKeysBlob != null)
                    .apply()
                finish(SyncResult(true, msg, needsPassphraseToImportKeys = needsPass))
            } catch (e: CancellationException) {
                _status.value = loadStatus()
                throw e
            } catch (e: Exception) {
                val msg = "Sync failed: ${e.message ?: "could not access file"}"
                prefs.edit()
                    .putString(KEY_LAST_MSG, msg)
                    .putString(KEY_LAST_ERROR, msg)
                    .apply()
                finish(SyncResult(false, msg))
            }
        }
    }

    override suspend fun pullBeforeRefresh(vin: String, maxAgeMs: Long): CachedVehicle? {
        val current = _status.value
        val hasLinked = _linkedSources.value.isNotEmpty()
        if ((!current.isConnected || !current.autoSync) && !hasLinked) return null
        val now = System.currentTimeMillis()
        // Debounce cloud reads to at most once every 30s across rapid multi-VIN refreshes.
        if (now - lastPullEpochMs > 30_000L) {
            if (current.isConnected && current.autoSync) {
                syncNow()
            }
            if (hasLinked) {
                syncAllLinkedSources()
            }
            lastPullEpochMs = System.currentTimeMillis()
        }
        val cached = repository.allCachedVehicles()[vin] ?: return null
        val ageMs = System.currentTimeMillis() - cached.state.fetchedAtEpochMs
        return if (ageMs in 0..maxAgeMs) cached else null
    }

    override suspend fun pushAfterRefresh(vin: String) {
        val current = _status.value
        if (!current.isConnected || !current.autoSync) return
        syncNow()
        if (_outgoingShares.value.isNotEmpty()) {
            syncAllOutgoingShares()
        }
    }

    private fun finish(result: SyncResult): SyncResult {
        _status.value = loadStatus()
        return result
    }

    private fun loadStatus(): SyncStatus {
        val backend = activeBackend()
        return SyncStatus(
            connectedUri = prefs.getString(KEY_URI, null),
            displayName = backend?.displayName ?: prefs.getString(KEY_NAME, null),
            providerType = backend?.providerType,
            locationDetail = backend?.locationDetail,
            isLocalOnly = backend?.isLocalOnly ?: false,
            isFileEncrypted = !prefs.getString(KEY_FILE_PASSPHRASE, null).isNullOrBlank(),
            autoSync = prefs.getBoolean(KEY_AUTO_SYNC, true),
            lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0L },
            lastPullEpochMs = prefs.getLong(KEY_LAST_PULL, 0L).takeIf { it > 0L },
            lastPushEpochMs = prefs.getLong(KEY_LAST_PUSH, 0L).takeIf { it > 0L },
            lastMessage = prefs.getString(KEY_LAST_MSG, null),
            lastError = prefs.getString(KEY_LAST_ERROR, null),
            hasEncryptedKeysInFile = prefs.getBoolean(KEY_HAS_ENC_KEYS, false),
            isSyncing = false,
        )
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    // --- AES-256-GCM + PBKDF2WithHmacSHA256 for optional encrypted API key backup ---

    private fun encryptAesGcm(plaintext: String, passphrase: String): EncryptedBlob {
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedBlob(
            saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
        )
    }

    private fun decryptAesGcm(blob: EncryptedBlob, passphrase: String): String? = runCatching {
        val salt = Base64.decode(blob.saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(blob.ivB64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(blob.ciphertextB64, Base64.NO_WRAP)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 100_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    data class EncryptedBlob(
        val saltB64: String,
        val ivB64: String,
        val ciphertextB64: String,
    )

    private data class EncryptedFileEnvelope(
        val alaraEncrypted: Boolean = false,
        val version: Int = 1,
        val blob: EncryptedBlob? = null,
    )

    private data class KeyBundleJson(val keysByVin: Map<String, String> = emptyMap())

    private data class CloudSyncPayload(
        val schemaVersion: Int = 2,
        val updatedAtEpochMs: Long = 0L,
        val shareReadOnly: Boolean? = null,
        val cachedVehicles: Map<String, CachedVehicle>? = null,
        val history: Map<String, List<VehicleSnapshot>>? = null,
        val specs: Map<String, VehicleSpec>? = null,
        val sessionCosts: Map<String, Map<String, SessionCostEntry>>? = null,
        val labelsByVin: Map<String, String>? = null,
        val encryptedKeys: EncryptedBlob? = null,
        val homeCurrencyCode: String? = null,
        val distanceUnitName: String? = null,
        val serviceLogs: List<ServiceEntry>? = null,
        val savedPlaces: List<SavedPlace>? = null,
        val evImpactSettings: EvImpactSettings? = null,
        val electricityTariff: ElectricityTariffConfig? = null,
        val chargeLimits: Map<String, VirtualChargeLimitConfig>? = null,
        val smartChargeSchedules: Map<String, SmartChargeScheduleConfig>? = null,
        val smartClimateSchedules: Map<String, List<SmartClimateSchedule>>? = null,
        val quickActionOrders: Map<String, String>? = null,
    )

    private companion object {
        const val PREFS_NAME = "cloud_sync_v1"
        const val KEY_PROVIDER = "sync_provider"
        const val KEY_URI = "sync_uri"
        const val KEY_NAME = "sync_name"
        const val KEY_AUTO_SYNC = "auto_sync"
        const val KEY_LAST_SYNC = "last_sync_ms"
        const val KEY_LAST_PULL = "last_pull_ms"
        const val KEY_LAST_PUSH = "last_push_ms"
        const val KEY_LAST_MSG = "last_msg"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_HAS_ENC_KEYS = "has_enc_keys"
        const val KEY_FILE_PASSPHRASE = "file_passphrase"
    }
}
