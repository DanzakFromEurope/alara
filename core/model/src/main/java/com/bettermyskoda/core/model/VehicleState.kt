package com.bettermyskoda.core.model

/**
 * Full snapshot of one vehicle as returned by `GET /api/v1/vehicles/{vin}`.
 * Nullable sections/fields mean "unknown" (not supported by the vehicle or not
 * retrievable at the moment) — never a specific value.
 */
data class VehicleState(
    val vin: String,
    val name: String?,
    val licensePlate: String?,
    val renderUrl: String?,
    val status: StatusSection?,
    val odometer: OdometerSection?,
    val fuelStatus: FuelSection?,
    val parkingPosition: ParkingSection?,
    val airConditioning: AcSection?,
    val auxiliaryHeating: AuxHeatingSection?,
    val activeVentilation: VentilationSection?,
    val charging: ChargingSection?,
    val chargingProfiles: ProfilesSection?,
    val operations: List<VehicleOperation>,
    /** Entries from the response `errors` list — codes plus human-readable text. */
    val apiErrors: List<VehicleError>,
    /** When this snapshot was fetched from the API (wall clock of the phone). */
    val fetchedAtEpochMs: Long,
)

/**
 * One entry of the response's `errors` array, e.g. `WINDOWS_DISABLED` with the reason
 * the section is missing. Not necessarily a problem — often "not supported".
 */
data class VehicleError(
    val type: String,
    val description: String?,
)

data class StatusSection(
    val overall: Map<String, String?>,
    val detail: Map<String, String?>,
    val capturedAtEpochMs: Long?,
)

data class OdometerSection(
    val mileageInKm: Long?,
    val capturedAtEpochMs: Long?,
)

data class FuelSection(
    val carType: String?,
    val adBlueRangeInKm: Double?,
    val totalRangeInKm: Double?,
    val primaryEngine: EngineRange?,
    val secondaryEngine: EngineRange?,
    val capturedAtEpochMs: Long?,
)

data class EngineRange(
    val engineType: String?,
    val stateOfChargeInPercent: Double?,
    val fuelLevelInPercent: Double?,
    val remainingRangeInKm: Double?,
)

data class ParkingSection(
    val state: String?,
    val latitude: Double?,
    val longitude: Double?,
    val formattedAddress: String?,
)

data class AcSection(
    val state: String?,
    val targetTemperatureCelsius: Double?,
    val reachEstimateEpochMs: Long?,
    val withoutExternalPower: Boolean?,
    val atUnlock: Boolean?,
    val windowHeatingEnabled: Boolean?,
    val windowHeatingFront: String?,
    val windowHeatingRear: String?,
    val capturedAtEpochMs: Long?,
)

data class AuxHeatingSection(
    val state: String?,
    val startMode: String?,
    val durationInSeconds: Long?,
    val targetTemperatureCelsius: Double?,
    val reachEstimateEpochMs: Long?,
    val capturedAtEpochMs: Long?,
)

data class VentilationSection(
    val state: String?,
    val durationInSeconds: Long?,
    val capturedAtEpochMs: Long?,
)

data class ChargingSection(
    val isVehicleInSavedLocation: Boolean?,
    val state: String?,
    val chargePowerInKw: Double?,
    val chargingRateInKmPerHour: Double?,
    val remainingTimeToFullInMinutes: Long?,
    val fullyChargedAtEpochMs: Long?,
    val chargingErrorReason: String?,
    val chargeType: String?,
    val plugConnectionState: String?,
    val plugLockState: String?,
    val batterySocInPercent: Int?,
    val batteryRangeInMeters: Long?,
    val targetSocInPercent: Int?,
    val batteryCareTargetInPercent: Int?,
    val preferredChargeMode: String?,
    val availableChargeModes: List<String>?,
    val chargingCareMode: String?,
    val autoUnlockPlugWhenCharged: String?,
    val maxChargeCurrentAc: String?,
    val maxChargeCurrentAcAmpere: Int?,
    val capturedAtEpochMs: Long?,
)

data class ProfilesSection(
    val profiles: List<ProfileSummary>,
    val currentPositionProfile: ProfileSummary?,
    val capturedAtEpochMs: Long?,
)

data class ProfileSummary(
    val id: Int?,
    val name: String?,
    val targetSocInPercent: Int?,
)

/**
 * Rate limit quota from the `RateLimit-*` response headers. The bucket is per API key
 * (and per VIN); the limit value may change without notice, so `limit` is whatever the
 * latest response reported.
 */
data class RateLimitInfo(
    val limit: Int,
    val remaining: Int,
    val resetAtEpochMs: Long,
) {
    companion object {
        /** Builds from raw header values; [resetSeconds] is relative to [nowMs]. */
        fun fromHeaders(limit: Int, remaining: Int, resetSeconds: Long, nowMs: Long) =
            RateLimitInfo(limit, remaining, nowMs + resetSeconds * 1000)
    }
}

/** Last-known state of a vehicle, persisted locally. Quota lives on [Account] (per API key). */
data class CachedVehicle(
    val state: VehicleState,
)
