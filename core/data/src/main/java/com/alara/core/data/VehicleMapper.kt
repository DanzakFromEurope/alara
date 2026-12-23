package com.alara.core.data

import com.alara.core.common.parseEpochMs
import com.alara.core.model.AcSection
import com.alara.core.model.AuxHeatingSection
import com.alara.core.model.ChargingSection
import com.alara.core.model.EngineRange
import com.alara.core.model.FuelSection
import com.alara.core.model.OdometerSection
import com.alara.core.model.ParkingSection
import com.alara.core.model.ProfileSummary
import com.alara.core.model.ProfilesSection
import com.alara.core.model.StatusSection
import com.alara.core.model.VehicleOperation
import com.alara.core.model.VehicleState
import com.alara.core.model.VentilationSection
import com.alara.core.network.dto.VehicleDto

/** Maps API DTOs to the domain model. Missing fields stay null ("unknown"). */
internal object VehicleMapper {

    fun toDomain(dto: VehicleDto, fallbackVin: String, fetchedAtEpochMs: Long): VehicleState {
        val v = dto
        return VehicleState(
            vin = v.vin ?: fallbackVin,
            name = v.name,
            licensePlate = v.licensePlate,
            renderUrl = v.renderUrl,
            status = v.status?.let { s ->
                StatusSection(
                    overall = mapOf(
                        "doorsLocked" to s.overall?.doorsLocked,
                        "locked" to s.overall?.locked,
                        "doors" to s.overall?.doors,
                        "windows" to s.overall?.windows,
                        "lights" to s.overall?.lights,
                        "reliableLockStatus" to s.overall?.reliableLockStatus,
                    ),
                    detail = mapOf(
                        "sunroof" to s.detail?.sunroof,
                        "trunk" to s.detail?.trunk,
                        "bonnet" to s.detail?.bonnet,
                    ),
                    capturedAtEpochMs = s.carCapturedTimestamp?.let { parseEpochMs(it) },
                )
            },
            odometer = v.odometer?.let {
                OdometerSection(it.mileageInKm, it.carCapturedTimestamp?.let { t -> parseEpochMs(t) })
            },
            fuelStatus = v.fuelStatus?.let { f ->
                FuelSection(
                    carType = f.carType,
                    adBlueRangeInKm = f.adBlueRange,
                    totalRangeInKm = f.totalRangeInKm,
                    primaryEngine = f.primaryEngineRange?.let(::toEngineRange),
                    secondaryEngine = f.secondaryEngineRange?.let(::toEngineRange),
                    capturedAtEpochMs = f.carCapturedTimestamp?.let { t -> parseEpochMs(t) },
                )
            },
            parkingPosition = v.parkingPosition?.let {
                ParkingSection(
                    state = it.state,
                    latitude = it.gpsCoordinates?.latitude,
                    longitude = it.gpsCoordinates?.longitude,
                    formattedAddress = it.formattedAddress,
                )
            },
            airConditioning = v.airConditioning?.let { a ->
                AcSection(
                    state = a.state,
                    targetTemperatureCelsius = a.targetTemperature?.takeIf { it.unit == "CELSIUS" }?.value,
                    reachEstimateEpochMs = a.estimatedReachOfTargetTemperatureAt?.let { t -> parseEpochMs(t) },
                    withoutExternalPower = a.airConditioningWithoutExternalPower,
                    atUnlock = a.airConditioningAtUnlock,
                    windowHeatingEnabled = a.windowHeating?.enabled,
                    windowHeatingFront = a.windowHeating?.front,
                    windowHeatingRear = a.windowHeating?.rear,
                    capturedAtEpochMs = a.carCapturedTimestamp?.let { t -> parseEpochMs(t) },
                )
            },
            auxiliaryHeating = v.auxiliaryHeating?.let { h ->
                AuxHeatingSection(
                    state = h.state,
                    startMode = h.startMode,
                    durationInSeconds = h.durationInSeconds,
                    targetTemperatureCelsius = h.targetTemperature?.takeIf { it.unit == "CELSIUS" }?.value,
                    reachEstimateEpochMs = h.estimatedReachOfTargetTemperatureAt?.let { t -> parseEpochMs(t) },
                    capturedAtEpochMs = h.carCapturedTimestamp?.let { t -> parseEpochMs(t) },
                )
            },
            activeVentilation = v.activeVentilation?.let {
                VentilationSection(it.state, it.durationInSeconds, it.carCapturedTimestamp?.let { t -> parseEpochMs(t) })
            },
            charging = v.charging?.let { c ->
                ChargingSection(
                    isVehicleInSavedLocation = c.isVehicleInSavedLocation,
                    state = c.status?.state,
                    chargePowerInKw = c.status?.chargePowerInKw,
                    chargingRateInKmPerHour = c.status?.chargingRateInKilometersPerHour,
                    remainingTimeToFullInMinutes = c.status?.remainingTimeToFullyChargedInMinutes,
                    fullyChargedAtEpochMs = c.status?.fullyChargedAt?.let { t -> parseEpochMs(t) },
                    chargingErrorReason = c.status?.chargingErrorReason,
                    chargeType = c.status?.chargeType,
                    plugConnectionState = c.status?.plugConnectionState,
                    plugLockState = c.status?.plugLockState,
                    batterySocInPercent = c.status?.battery?.stateOfChargeInPercent,
                    batteryRangeInMeters = c.status?.battery?.remainingCruisingRangeInMeters,
                    targetSocInPercent = c.settings?.targetStateOfChargeInPercent,
                    batteryCareTargetInPercent = c.settings?.batteryCareModeTargetValueInPercent,
                    preferredChargeMode = c.settings?.preferredChargeMode,
                    availableChargeModes = c.settings?.availableChargeModes,
                    chargingCareMode = c.settings?.chargingCareMode,
                    autoUnlockPlugWhenCharged = c.settings?.autoUnlockPlugWhenCharged,
                    maxChargeCurrentAc = c.settings?.maxChargeCurrentAc,
                    maxChargeCurrentAcAmpere = c.settings?.maxChargeCurrentAcAmpere,
                    capturedAtEpochMs = c.carCapturedTimestamp?.let { t -> parseEpochMs(t) },
                )
            },
            chargingProfiles = v.chargingProfiles?.let { p ->
                ProfilesSection(
                    profiles = p.profiles.orEmpty().map {
                        ProfileSummary(it.id, it.name, it.settings?.targetStateOfChargeInPercent)
                    },
                    currentPositionProfile = p.currentVehiclePositionProfile?.let {
                        ProfileSummary(it.id, it.name, it.targetStateOfChargeInPercent)
                    },
                    capturedAtEpochMs = p.carCapturedTimestamp?.let { t -> parseEpochMs(t) },
                )
            },
            operations = v.operations.orEmpty().mapNotNull { op ->
                op.name?.let { name ->
                    VehicleOperation(
                        name = name,
                        requiresSpin = op.requiresSpin == true,
                        dependentParameters = op.vehicleDependentParameters.orEmpty().mapNotNull { it.name },
                    )
                }
            },
            apiErrors = emptyList(), // filled by caller from response.errors
            fetchedAtEpochMs = fetchedAtEpochMs,
        )
    }

    private fun toEngineRange(e: com.alara.core.network.dto.EngineRangeDto) = EngineRange(
        engineType = e.engineType,
        stateOfChargeInPercent = e.currentSoCInPercent,
        fuelLevelInPercent = e.currentFuelLevelInPercent,
        remainingRangeInKm = e.remainingRangeInKm,
    )
}
