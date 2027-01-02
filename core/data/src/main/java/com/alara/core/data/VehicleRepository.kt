package com.alara.core.data

import com.alara.core.common.AppDispatchers
import com.alara.core.common.parseEpochMs
import com.alara.core.model.Account
import com.alara.core.model.AcSection
import com.alara.core.model.ApiException
import com.alara.core.model.AuxHeatingSection
import com.alara.core.model.CachedVehicle
import com.alara.core.model.CommandOutcome
import com.alara.core.model.ProblemTypes
import com.alara.core.model.RateLimitInfo
import com.alara.core.model.AppCurrency
import com.alara.core.model.DistanceUnit
import com.alara.core.model.ThemeMode
import com.alara.core.model.VehicleCommand
import com.alara.core.model.VehicleError
import com.alara.core.model.VehicleInfo
import com.alara.core.model.VehicleLoadResult
import com.alara.core.model.VehicleSpec
import com.alara.core.model.VehicleState
import com.alara.core.model.VentilationSection
import com.alara.core.model.VinValidator
import com.alara.core.network.ApiErrors
import com.alara.core.network.SkodaApi
import com.alara.core.network.SkodaApiFactory
import com.alara.core.network.dto.ChargingCurrentRequest
import com.alara.core.network.dto.ChargingLimitRequest
import com.alara.core.network.dto.ChargingProfileSettingsDto
import com.alara.core.network.dto.ChargeModeRequest
import com.alara.core.network.dto.StartAirConditioningRequest
import com.alara.core.network.dto.StartAuxiliaryHeatingRequest
import com.alara.core.network.dto.TargetTemperatureRequest
import com.alara.core.storage.AccountStore
import com.alara.core.storage.SecureKeyStore
import com.alara.core.storage.SettingsStore
import com.alara.core.storage.VehicleCacheStore
import com.alara.core.storage.VehicleHistoryStore
import com.alara.core.storage.VehicleSpecStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Headers
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

/**
 * Single entry point for accounts and vehicle data. Holds one [SkodaApi] per account
 * (the API key is per-account), so multi-account support is just a map of accounts.
 *
 * Rate limiting: the limit is per API key, and a key covers exactly one VIN, so the
 * bucket is per car. Its value may change without notice, so the `RateLimit-Limit`
 * header is authoritative. Every response's `RateLimit-*` headers (including 429s)
 * are recorded on the account ([Account.quota]); [refreshVehicle] refuses to call the
 * API while the key's quota is exhausted and returns the cached state instead.
 */
/** Optional cloud-sync hook wired by the app module (Google Drive / OneDrive via SAF). */
interface CloudSyncHook {
    /** Pulls & merges from cloud; returns the cached vehicle if its age is within [maxAgeMs]. */
    suspend fun pullBeforeRefresh(vin: String, maxAgeMs: Long): CachedVehicle?
    /** Pushes updated local state to cloud after a fresh API fetch. */
    suspend fun pushAfterRefresh(vin: String)
}

class VehicleRepository(
    private val accountStore: AccountStore,
    private val keyStore: SecureKeyStore,
    private val cacheStore: VehicleCacheStore,
    private val settingsStore: SettingsStore,
    private val apiFactory: SkodaApiFactory,
    private val historyStore: VehicleHistoryStore,
    private val specStore: VehicleSpecStore,
    private val weatherClient: WeatherClient,
    private val dispatchers: AppDispatchers,
    private val rangeIsochroneClient: RangeIsochroneClient = RangeIsochroneClient(),
) {

    /** Optional cloud-file sync hook (Google Drive / OneDrive via SAF). */
    @Volatile var cloudSyncHook: CloudSyncHook? = null

    val accounts: Flow<List<Account>> = accountStore.accounts

    /** Current API base URL (real API by default; mock server override for development). */
    val apiBaseUrl: Flow<String> = settingsStore.apiBaseUrl

    /** Locally recorded odometer/fuel/SoC snapshots for one VIN (driving data). */
    fun historyFor(vin: String): Flow<List<com.alara.core.model.VehicleSnapshot>> =
        historyStore.forVin(vin)

    /** Locally recorded snapshots across all VINs (fleet overview in Metrics). */
    val allHistory: Flow<Map<String, List<com.alara.core.model.VehicleSnapshot>>> =
        historyStore.history

    /** Outside temperature at the given coordinates (Open-Meteo, no API key). */
    suspend fun outsideTemperatureCelsius(latitude: Double, longitude: Double): Double? =
        weatherClient.currentTemperatureCelsius(latitude, longitude)

    /** Road-network reachability polygons for the vehicle's current range (OSM Valhalla). */
    suspend fun rangePolygons(latitude: Double, longitude: Double, totalRangeKm: Double): RangePolygons? =
        rangeIsochroneClient.fetchRangePolygons(latitude, longitude, totalRangeKm)

    /** Owner-entered details the API does not provide (trim, engine, tank size, …). */
    fun specFor(vin: String): Flow<VehicleSpec> = specStore.forVin(vin)

    suspend fun updateSpec(vin: String, spec: VehicleSpec) = specStore.update(vin, spec)

    /** VIN of the last vehicle screen opened — drives the "Car" tab. */
    val lastVehicleVin: Flow<String?> = settingsStore.lastVehicleVin

    suspend fun setLastVehicleVin(vin: String) = withContext(dispatchers.io) {
        settingsStore.setLastVehicleVin(vin)
    }

    /**
     * Auto-selects the first available VIN when the stored last-vehicle VIN is null/blank
     * or no longer belongs to any account (e.g. right after a cloud sync import on a fresh
     * install), so the Car tab loads immediately instead of spinning. VINs in [excludedVins]
     * (e.g. offline demo cars while demo mode is off) are skipped. Returns the VIN that is
     * selected after this call, or null when there are no accounts at all.
     */
    suspend fun ensureLastVehicleVin(excludedVins: Set<String> = emptySet()): String? =
        withContext(dispatchers.io) {
            val allVins = accounts.first().flatMap { it.vehicleVins }
            val current = settingsStore.lastVehicleVin.first()
            if (!current.isNullOrBlank() && current in allVins) return@withContext current
            val fallback = allVins.firstOrNull { it !in excludedVins } ?: allVins.firstOrNull()
            if (fallback != null && fallback != current) {
                settingsStore.setLastVehicleVin(fallback)
            }
            fallback
        }

    /** VIN the home screen widget is paged to; independent of the app's selected car. */
    val widgetVehicleVin: Flow<String?> = settingsStore.widgetVehicleVin

    suspend fun setWidgetVehicleVin(vin: String) = withContext(dispatchers.io) {
        settingsStore.setWidgetVehicleVin(vin)
    }

    /** Light/dark/system appearance choice. */
    val themeMode: Flow<ThemeMode> = settingsStore.themeMode

    suspend fun setThemeMode(mode: ThemeMode) = withContext(dispatchers.io) {
        settingsStore.setThemeMode(mode)
    }

    /** Metric (km) vs Imperial (mi) display preference. */
    val distanceUnit: Flow<DistanceUnit> = settingsStore.distanceUnit

    suspend fun setDistanceUnit(unit: DistanceUnit) = withContext(dispatchers.io) {
        settingsStore.setDistanceUnit(unit)
    }

    /** Home display currency. */
    val homeCurrency: Flow<AppCurrency> = settingsStore.homeCurrency

    suspend fun setHomeCurrency(currency: AppCurrency) = withContext(dispatchers.io) {
        settingsStore.setHomeCurrency(currency)
    }

    /**
     * Overrides the API base URL (mock server during development). Stored quotas belong
     * to the previous endpoint, so they are cleared when the URL actually changes.
     */
    suspend fun setApiBaseUrl(url: String) = withContext(dispatchers.io) {
        val before = settingsStore.apiBaseUrl.first()
        settingsStore.setApiBaseUrl(url)
        if (before != settingsStore.apiBaseUrl.first()) {
            accountStore.clearQuotas()
        }
    }

    /** Last-known state + quota per VIN (offline-first source of truth for the UI). */
    val vehicleCache: Flow<Map<String, CachedVehicle>> = cacheStore.cache

    fun cachedVehicle(vin: String): Flow<CachedVehicle?> =
        cacheStore.cache.map { it[vin] }

    /** The account (API key) that covers [vin], including its live quota. */
    fun accountFor(vin: String): Flow<Account?> =
        accounts.map { list -> list.find { vin in it.vehicleVins } }

    private val apiByAccount = ConcurrentHashMap<String, SkodaApi>()

    private suspend fun apiFor(accountId: String, apiKey: String): SkodaApi {
        val baseUrl = settingsStore.apiBaseUrl.first()
        return apiByAccount.getOrPut("$accountId|$baseUrl") { apiFactory.create(apiKey, baseUrl) }
    }

    /**
     * Checks a candidate API key + VIN pair without persisting anything.
     * Returns the vehicle info plus the key expiry reported by the API.
     */
    suspend fun verifyVehicle(apiKey: String, rawVin: String): VerificationResult =
        withContext(dispatchers.io) {
            val vin = VinValidator.normalize(rawVin)
            val api = apiFactory.create(apiKey.trim(), settingsStore.apiBaseUrl.first())
            val response = ApiErrors.call { api.getVehicle(vin, "info") }
            val vehicle = response.body()?.vehicle
                ?: throw ApiException(response.code(), null, "Vehicle data missing in response")
            VerificationResult(
                info = VehicleInfo(
                    vin = vehicle.vin ?: vin,
                    name = vehicle.name,
                    licensePlate = vehicle.licensePlate,
                    renderUrl = vehicle.renderUrl,
                    accountId = "",
                    fetchedAtEpochMs = System.currentTimeMillis(),
                ),
                keyExpiresAtEpochMs = response.headers()[HEADER_KEY_EXPIRES]?.let { parseEpochMs(it) },
            )
        }

    /**
     * Fetches the full vehicle state (all `include` parts), records the rate-limit quota
     * and caches the result. Throws [ApiException] on API errors.
     */
    suspend fun fetchVehicle(account: Account, rawVin: String): VehicleState =
        withContext(dispatchers.io) {
            val apiKey = keyStore.getApiKey(account.id)
                ?: throw ApiException(401, ProblemTypes.API_KEY_EXPIRED, "No API key stored for this account")
            val vin = VinValidator.normalize(rawVin)
            val response = ApiErrors.call { apiFor(account.id, apiKey).getVehicle(vin, null) }
            parseQuota(response.headers())?.let { accountStore.setQuota(account.id, it) }
            response.headers()[HEADER_KEY_EXPIRES]
                ?.let { parseEpochMs(it) }
                ?.let { accountStore.setKeyExpiry(account.id, it) }
            val body = response.body()
            val vehicle = body?.vehicle
                ?: throw ApiException(response.code(), null, "Vehicle data missing in response")
            val state = VehicleMapper.toDomain(vehicle, vin, System.currentTimeMillis())
                .copy(apiErrors = body.errors.orEmpty().mapNotNull { e -> e.type?.let { VehicleError(it, e.description) } })
            cacheStore.put(CachedVehicle(state))
            state
        }

    /**
     * Quota-aware refresh of one vehicle: checks cloud sync first if within [cloudFreshnessMs]
     * (unless [forceApi] is true), handles read-only cloud-synced vehicles without an API key,
     * otherwise fetches fresh state from Škoda's API and pushes to cloud.
     */
    suspend fun refreshVehicle(
        account: Account,
        rawVin: String,
        forceApi: Boolean = false,
        cloudFreshnessMs: Long = 2L * 60 * 1000L,
    ): RefreshOutcome =
        withContext(dispatchers.io) {
            val vin = VinValidator.normalize(rawVin)
            val hasApiKey = keyStore.getApiKey(account.id) != null

            // Read-only cloud-synced vehicle (no local API key): pull latest state from shared cloud file.
            if (!hasApiKey) {
                val fromCloud = runCatching {
                    cloudSyncHook?.pullBeforeRefresh(vin, Long.MAX_VALUE)
                }.getOrNull()
                val best = fromCloud ?: cacheStore.cache.first()[vin]
                return@withContext if (best != null) {
                    RefreshOutcome.Fresh(best)
                } else {
                    RefreshOutcome.Error(
                        vin,
                        ApiException(401, ProblemTypes.API_KEY_EXPIRED, "Read-only car — waiting for cloud sync data"),
                        null,
                    )
                }
            }

            // Cloud-first freshness check: if another device fetched this VIN recently, skip Škoda API.
            if (!forceApi) {
                val freshFromCloud = runCatching {
                    cloudSyncHook?.pullBeforeRefresh(vin, cloudFreshnessMs)
                }.getOrNull()
                if (freshFromCloud != null) {
                    return@withContext RefreshOutcome.Fresh(freshFromCloud)
                }
            }

            val cached = cacheStore.cache.first()[vin]
            // Quota is per API key (account) — and a key covers exactly one VIN.
            val quota = accounts.first().find { it.id == account.id }?.quota
            if (quota != null && quota.remaining <= 0 && System.currentTimeMillis() < quota.resetAtEpochMs) {
                return@withContext RefreshOutcome.RateLimited(vin, quota, cached)
            }
            try {
                val state = fetchVehicle(account, vin)
                // No API endpoint for trips/statistics — record a local snapshot so the
                // "driving data" view can compute per-day distances.
                val outsideTemp = state.parkingPosition?.let { p ->
                    if (p.latitude != null && p.longitude != null) {
                        runCatching { weatherClient.currentTemperatureCelsius(p.latitude!!, p.longitude!!) }.getOrNull()
                    } else null
                }
                historyStore.record(vin, state, outsideTempC = outsideTemp)
                runCatching { cloudSyncHook?.pushAfterRefresh(vin) }
                RefreshOutcome.Fresh(CachedVehicle(state))
            } catch (e: ApiException) {
                // A 429 carries the exhausted quota in its headers — record it so we
                // stop calling this key until the reset.
                e.rateLimit?.let { accountStore.setQuota(account.id, it) }
                if (e.hasProblemType(ProblemTypes.RATE_LIMIT_EXCEEDED)) {
                    RefreshOutcome.RateLimited(vin, e.rateLimit ?: quota, cacheStore.cache.first()[vin])
                } else {
                    RefreshOutcome.Error(vin, e, cacheStore.cache.first()[vin])
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RefreshOutcome.Error(
                    vin,
                    ApiException(-1, null, e.message ?: "Network error"),
                    cacheStore.cache.first()[vin],
                )
            }
        }

    /** Refreshes every VIN of every account, quota-aware. Never throws; per-vehicle outcome. */
    suspend fun refreshAll(): List<VehicleLoadResult> = coroutineScope {
        val accounts = accounts.first()
        accounts.flatMap { account ->
            account.vehicleVins.map { vin ->
                async(dispatchers.io) {
                    refreshVehicle(account, vin).toLoadResult(account.id)
                }
            }
        }
    }.awaitAll()

    /**
     * Refreshes a single VIN, used by the home screen widget so that only the key of
     * the displayed car spends quota. Returns null when no account owns the VIN.
     */
    suspend fun refreshByVin(rawVin: String): VehicleLoadResult? {
        val vin = VinValidator.normalize(rawVin)
        val account = accounts.first()
            .find { account -> account.vehicleVins.any { VinValidator.normalize(it) == vin } }
            ?: return null
        return refreshVehicle(account, vin).toLoadResult(account.id)
    }

    private fun RefreshOutcome.toLoadResult(accountId: String): VehicleLoadResult = when (this) {
        is RefreshOutcome.Fresh ->
            VehicleLoadResult.Success(cached.state.vin, accountId, cached.state.toInfo(accountId))
        is RefreshOutcome.RateLimited ->
            VehicleLoadResult.RateLimited(vin, accountId, quota, cached?.state?.toInfo(accountId))
        is RefreshOutcome.Error ->
            VehicleLoadResult.Failure(vin, accountId, error)
    }

    /**
     * Sends a remote command to one vehicle (202 = accepted, applied asynchronously by
     * the car). Records the `RateLimit-*` headers of the command response into the
     * cache, since commands count against the per-VIN quota too. Never throws;
     * API errors come back as [CommandOutcome.Rejected].
     */
    suspend fun sendCommand(account: Account, rawVin: String, command: VehicleCommand): CommandOutcome =
        withContext(dispatchers.io) {
            val vin = VinValidator.normalize(rawVin)
            // Offline demo garage (demo_* accounts): never call the network — apply the
            // command to the cached state locally so demo cars have working controls.
            if (isDemoAccount(account.id)) {
                return@withContext if (applyDemoCommand(vin, command)) {
                    CommandOutcome.Accepted
                } else {
                    CommandOutcome.Rejected(
                        ApiException(404, null, "Demo car $vin is not in the local cache"),
                    )
                }
            }
            val apiKey = keyStore.getApiKey(account.id)
                ?: return@withContext CommandOutcome.Rejected(
                    ApiException(401, ProblemTypes.API_KEY_EXPIRED, "No API key stored for this account")
                )
            val api = apiFor(account.id, apiKey)
            try {
                val response = when (command) {
                    is VehicleCommand.StartCharging ->
                        ApiErrors.call { api.startCharging(vin) }
                    is VehicleCommand.StopCharging ->
                        ApiErrors.call { api.stopCharging(vin) }
                    is VehicleCommand.SetChargingCurrent ->
                        ApiErrors.call {
                            api.setChargingCurrent(
                                vin,
                                ChargingCurrentRequest(
                                    chargingCurrent = command.chargingCurrent,
                                    maxChargingCurrentAmpere = command.maxChargingCurrentAmpere,
                                ),
                            )
                        }
                    is VehicleCommand.SetChargingLimit ->
                        ApiErrors.call { api.setChargingLimit(vin, ChargingLimitRequest(command.targetSocInPercent)) }
                    is VehicleCommand.SetChargeMode ->
                        ApiErrors.call { api.setChargeMode(vin, ChargeModeRequest(command.chargeMode)) }
                    is VehicleCommand.SetChargingProfileTargetSoc -> {
                        // PUT replaces the whole profile: read it back first and only change the target SoC.
                        val current = ApiErrors.call { api.getVehicle(vin, "chargingProfiles") }.body()?.vehicle
                        val profile = current?.chargingProfiles?.profiles.orEmpty()
                            .find { it.id?.toLong() == command.profileId }
                            ?: throw ApiException(404, null, "Charging profile ${command.profileId} not found")
                        ApiErrors.call {
                            api.updateChargingProfile(
                                vin,
                                command.profileId,
                                profile.copy(
                                    settings = (profile.settings ?: ChargingProfileSettingsDto(
                                        maxChargingCurrent = null,
                                        minBatteryStateOfCharge = null,
                                        targetStateOfChargeInPercent = null,
                                        autoUnlockPlugWhenCharged = null,
                                    )).copy(
                                        targetStateOfChargeInPercent = command.targetSocInPercent,
                                    ),
                                ),
                            )
                        }
                    }
                    is VehicleCommand.StartAirConditioning ->
                        ApiErrors.call {
                            api.startAirConditioning(
                                vin,
                                StartAirConditioningRequest(
                                    targetTemperature = TargetTemperatureRequest(command.targetTemperatureCelsius),
                                    airConditioningWithoutExternalPower = command.withoutExternalPower,
                                ),
                            )
                        }
                    is VehicleCommand.StopAirConditioning ->
                        ApiErrors.call { api.stopAirConditioning(vin) }
                    is VehicleCommand.StartAuxiliaryHeating ->
                        ApiErrors.call {
                            api.startAuxiliaryHeating(
                                vin,
                                StartAuxiliaryHeatingRequest(
                                    targetTemperature = command.targetTemperatureCelsius?.let { TargetTemperatureRequest(it) },
                                    spin = command.spin,
                                    durationInSeconds = command.durationInSeconds,
                                    startMode = command.startMode,
                                ),
                            )
                        }
                    is VehicleCommand.StopAuxiliaryHeating ->
                        ApiErrors.call { api.stopAuxiliaryHeating(vin) }
                    is VehicleCommand.StartActiveVentilation ->
                        ApiErrors.call { api.startActiveVentilation(vin) }
                    is VehicleCommand.StopActiveVentilation ->
                        ApiErrors.call { api.stopActiveVentilation(vin) }
                }
                parseQuota(response.headers())?.let { accountStore.setQuota(account.id, it) }
                response.headers()[HEADER_KEY_EXPIRES]
                    ?.let { parseEpochMs(it) }
                    ?.let { accountStore.setKeyExpiry(account.id, it) }
                CommandOutcome.Accepted
            } catch (e: ApiException) {
                e.rateLimit?.let { accountStore.setQuota(account.id, it) }
                CommandOutcome.Rejected(e)
            }
        }

    /**
     * Applies [command] to a demo car's cached state in place (no network), mirroring what
     * the real car would report back a few seconds after accepting the command. Returns
     * false when the VIN is not in the local cache.
     */
    private suspend fun applyDemoCommand(vin: String, command: VehicleCommand): Boolean {
        val cached = cacheStore.cache.first()[vin] ?: return false
        val now = System.currentTimeMillis()
        val s = cached.state
        val updated = when (command) {
            is VehicleCommand.StartCharging -> {
                val c = s.charging
                s.copy(
                    charging = c?.copy(
                        state = "CHARGING",
                        chargePowerInKw = c.chargePowerInKw?.takeIf { it > 0.0 } ?: 3.6,
                        chargingRateInKmPerHour = c.chargingRateInKmPerHour ?: 25.0,
                        remainingTimeToFullInMinutes = c.remainingTimeToFullInMinutes ?: 90,
                        fullyChargedAtEpochMs = now + 90 * 60_000L,
                        plugConnectionState = "CONNECTED",
                        plugLockState = "LOCKED",
                        capturedAtEpochMs = now,
                    ),
                    fetchedAtEpochMs = now,
                )
            }
            is VehicleCommand.StopCharging -> s.copy(
                charging = s.charging?.copy(
                    state = "READY_FOR_CHARGING",
                    chargePowerInKw = null,
                    chargingRateInKmPerHour = null,
                    remainingTimeToFullInMinutes = null,
                    fullyChargedAtEpochMs = null,
                    plugLockState = "UNLOCKED",
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.SetChargingLimit -> s.copy(
                charging = s.charging?.copy(
                    targetSocInPercent = command.targetSocInPercent,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.SetChargingCurrent -> s.copy(
                charging = s.charging?.copy(
                    maxChargeCurrentAc = command.chargingCurrent,
                    maxChargeCurrentAcAmpere = command.maxChargingCurrentAmpere,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.SetChargeMode -> s.copy(
                charging = s.charging?.copy(
                    preferredChargeMode = command.chargeMode,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.SetChargingProfileTargetSoc -> {
                val profiles = s.chargingProfiles
                if (profiles == null) {
                    s.copy(fetchedAtEpochMs = now)
                } else {
                    s.copy(
                        chargingProfiles = profiles.copy(
                            profiles = profiles.profiles.map { p ->
                                if (p.id?.toLong() == command.profileId) {
                                    p.copy(targetSocInPercent = command.targetSocInPercent)
                                } else {
                                    p
                                }
                            },
                            capturedAtEpochMs = now,
                        ),
                        fetchedAtEpochMs = now,
                    )
                }
            }
            is VehicleCommand.StartAirConditioning -> s.copy(
                airConditioning = (s.airConditioning ?: AcSection(
                    state = null,
                    targetTemperatureCelsius = null,
                    reachEstimateEpochMs = null,
                    withoutExternalPower = null,
                    atUnlock = null,
                    windowHeatingEnabled = null,
                    windowHeatingFront = null,
                    windowHeatingRear = null,
                    capturedAtEpochMs = null,
                )).copy(
                    state = "ON",
                    targetTemperatureCelsius = command.targetTemperatureCelsius,
                    withoutExternalPower = command.withoutExternalPower,
                    reachEstimateEpochMs = now + 20 * 60_000L,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.StopAirConditioning -> s.copy(
                airConditioning = s.airConditioning?.copy(
                    state = "OFF",
                    reachEstimateEpochMs = null,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.StartAuxiliaryHeating -> s.copy(
                auxiliaryHeating = (s.auxiliaryHeating ?: AuxHeatingSection(
                    state = null,
                    startMode = null,
                    durationInSeconds = null,
                    targetTemperatureCelsius = null,
                    reachEstimateEpochMs = null,
                    capturedAtEpochMs = null,
                )).copy(
                    state = "ON",
                    startMode = command.startMode,
                    durationInSeconds = command.durationInSeconds?.toLong(),
                    targetTemperatureCelsius = command.targetTemperatureCelsius,
                    reachEstimateEpochMs = now + 20 * 60_000L,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.StopAuxiliaryHeating -> s.copy(
                auxiliaryHeating = s.auxiliaryHeating?.copy(
                    state = "OFF",
                    reachEstimateEpochMs = null,
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.StartActiveVentilation -> s.copy(
                activeVentilation = (s.activeVentilation ?: VentilationSection(
                    state = null,
                    durationInSeconds = null,
                    capturedAtEpochMs = null,
                )).copy(
                    state = "ON",
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
            is VehicleCommand.StopActiveVentilation -> s.copy(
                activeVentilation = s.activeVentilation?.copy(
                    state = "OFF",
                    capturedAtEpochMs = now,
                ),
                fetchedAtEpochMs = now,
            )
        }
        cacheStore.put(CachedVehicle(updated))
        return true
    }

    private fun parseQuota(headers: Headers): RateLimitInfo? {
        val limit = headers["RateLimit-Limit"]?.toIntOrNull() ?: return null
        val remaining = headers["RateLimit-Remaining"]?.toIntOrNull() ?: return null
        val resetSeconds = headers["RateLimit-Reset"]?.toLongOrNull() ?: return null
        return RateLimitInfo(limit, remaining, System.currentTimeMillis() + resetSeconds * 1000)
    }

    suspend fun addAccount(
        label: String,
        apiKey: String,
        vins: List<String>,
        keyExpiresAtEpochMs: Long? = null,
    ): Account = withContext(dispatchers.io) {
        val normalizedVins = vins.map { VinValidator.normalize(it) }.distinct()
        val normalizedSet = normalizedVins.toSet()
        // Automatically replace any cloud-only (no API key) placeholder account for the same VIN(s)
        val existingCloudPlaceholders = accountStore.accounts.first().filter { existing ->
            (existing.id.startsWith("cloud_") || existing.label.endsWith(" (Cloud)")) &&
                keyStore.getApiKey(existing.id).isNullOrBlank() &&
                existing.vehicleVins.isNotEmpty() &&
                existing.vehicleVins.all { VinValidator.normalize(it) in normalizedSet }
        }
        existingCloudPlaceholders.forEach { old ->
            accountStore.removeAccount(old.id)
        }
        val account = Account(
            id = UUID.randomUUID().toString(),
            label = label.ifBlank { "Skoda car" },
            vehicleVins = normalizedVins,
            createdAtEpochMs = System.currentTimeMillis(),
            keyExpiresAtEpochMs = keyExpiresAtEpochMs,
        )
        keyStore.saveApiKey(account.id, apiKey.trim())
        accountStore.addAccount(account)
        apiByAccount["${account.id}|${settingsStore.apiBaseUrl.first()}"] =
            apiFactory.create(apiKey.trim(), settingsStore.apiBaseUrl.first())
        account
    }

    /** Upgrades a view-only cloud placeholder account in-place by attaching a real API key. */
    suspend fun upgradeCloudAccount(
        accountId: String,
        apiKey: String,
        newLabel: String,
    ) = withContext(dispatchers.io) {
        val old = accountStore.accounts.first().find { it.id == accountId } ?: return@withContext
        val cleanedLabel = newLabel.trim().removeSuffix(" (Cloud)").ifBlank { "Skoda car" }
        addAccount(
            label = cleanedLabel,
            apiKey = apiKey,
            vins = old.vehicleVins,
            keyExpiresAtEpochMs = old.keyExpiresAtEpochMs,
        )
    }

    suspend fun renameAccount(accountId: String, label: String) = withContext(dispatchers.io) {
        accountStore.setLabel(accountId, label.trim().ifBlank { "Skoda car" })
    }

    suspend fun removeAccount(accountId: String) = withContext(dispatchers.io) {
        val vins = accountStore.accounts.first().find { it.id == accountId }?.vehicleVins.orEmpty()
        keyStore.deleteApiKey(accountId)
        accountStore.removeAccount(accountId)
        apiByAccount.keys.removeIf { it.startsWith("$accountId|") }
        vins.forEach { cacheStore.remove(it) }
    }

    /** Snapshot of all cached vehicles for cloud file sync. */
    suspend fun allCachedVehicles(): Map<String, CachedVehicle> = cacheStore.cache.first()

    /** Snapshot of all owner-entered specs for cloud file sync. */
    fun allSpecs(): Map<String, VehicleSpec> = specStore.specs.value

    /** Snapshot of all local history for cloud file sync. */
    fun allHistorySnapshot(): Map<String, List<com.alara.core.model.VehicleSnapshot>> =
        historyStore.history.value

    /** Returns `vin -> apiKey` for accounts with a local API key (used ONLY for passphrase-encrypted export). */
    fun hasApiKey(accountId: String): Boolean = !keyStore.getApiKey(accountId).isNullOrBlank()

    /** True for offline demo-garage accounts, which get full local control without an API key. */
    fun isDemoAccount(accountId: String): Boolean = accountId.startsWith(DEMO_ACCOUNT_PREFIX)

    /** True when this account may send remote commands: a stored API key or a demo account. */
    fun hasFullControl(accountId: String): Boolean = isDemoAccount(accountId) || hasApiKey(accountId)

    suspend fun exportApiKeysByVin(): Map<String, String> = withContext(dispatchers.io) {
        val out = LinkedHashMap<String, String>()
        accounts.first().forEach { acc ->
            val key = keyStore.getApiKey(acc.id) ?: return@forEach
            acc.vehicleVins.forEach { vin -> out[vin] = key }
        }
        out
    }

    /** Merges cloud-synced vehicles, history, specs, and optional decrypted API keys into local storage. */
    suspend fun mergeCloudData(
        cachedVehicles: Map<String, CachedVehicle>,
        history: Map<String, List<com.alara.core.model.VehicleSnapshot>>,
        specs: Map<String, VehicleSpec>,
        labelsByVin: Map<String, String>,
        decryptedApiKeysByVin: Map<String, String> = emptyMap(),
    ) = withContext(dispatchers.io) {
        cachedVehicles.values.forEach { cacheStore.putIfNewer(it) }
        history.forEach { (vin, snaps) -> historyStore.mergeSnapshots(vin, snaps) }
        specs.forEach { (vin, spec) ->
            if (!spec.isEmpty && specStore.specs.value[vin] == null) {
                specStore.update(vin, spec)
            }
        }
        val existingAccounts = accounts.first()
        val existingVins = existingAccounts.flatMap { it.vehicleVins }.toSet()

        // Import decrypted API keys into existing or new accounts.
        decryptedApiKeysByVin.forEach { (vin, apiKey) ->
            val existingAcc = existingAccounts.firstOrNull { vin in it.vehicleVins }
            if (existingAcc != null) {
                if (keyStore.getApiKey(existingAcc.id) == null) {
                    keyStore.saveApiKey(existingAcc.id, apiKey)
                }
                if (existingAcc.label.endsWith(" (Cloud)")) {
                    accountStore.setLabel(existingAcc.id, existingAcc.label.removeSuffix(" (Cloud)"))
                }
            } else {
                val id = UUID.randomUUID().toString()
                val label = labelsByVin[vin] ?: cachedVehicles[vin]?.state?.name ?: vin
                keyStore.saveApiKey(id, apiKey)
                accountStore.addAccount(
                    Account(
                        id = id,
                        label = label,
                        vehicleVins = listOf(vin),
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }

        // Also clean up "(Cloud)" suffix on any account that already has a local API key.
        existingAccounts.forEach { acc ->
            if (acc.label.endsWith(" (Cloud)") && keyStore.getApiKey(acc.id) != null) {
                accountStore.setLabel(acc.id, acc.label.removeSuffix(" (Cloud)"))
            }
        }

        // Read-only viewer mode: create a keyless account entry for any cloud VIN not yet in local Garage.
        val updatedVins = accounts.first().flatMap { it.vehicleVins }.toSet()
        cachedVehicles.keys.forEach { vin ->
            if (vin !in updatedVins && vin !in existingVins) {
                val id = UUID.randomUUID().toString()
                val baseLabel = labelsByVin[vin] ?: cachedVehicles[vin]?.state?.name ?: vin
                accountStore.addAccount(
                    Account(
                        id = id,
                        label = "$baseLabel (Cloud)",
                        vehicleVins = listOf(vin),
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    sealed interface RefreshOutcome {
        data class Fresh(val cached: CachedVehicle) : RefreshOutcome
        data class RateLimited(val vin: String, val quota: RateLimitInfo?, val cached: CachedVehicle?) : RefreshOutcome
        data class Error(val vin: String, val error: ApiException, val cached: CachedVehicle?) : RefreshOutcome
    }

    data class VerificationResult(
        val info: VehicleInfo,
        val keyExpiresAtEpochMs: Long?,
    )

    private companion object {
        const val HEADER_KEY_EXPIRES = "X-API-Key-Expires-At"
    }
}

private fun VehicleState.toInfo(accountId: String) = VehicleInfo(
    vin = vin,
    name = name,
    licensePlate = licensePlate,
    renderUrl = renderUrl,
    accountId = accountId,
    fetchedAtEpochMs = fetchedAtEpochMs,
)

/** Account-id prefix of the offline demo garage (owned by the app module's DemoModeManager). */
private const val DEMO_ACCOUNT_PREFIX = "demo_"
