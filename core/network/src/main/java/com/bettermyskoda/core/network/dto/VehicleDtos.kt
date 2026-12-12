package com.bettermyskoda.core.network.dto

import com.google.gson.annotations.SerializedName

/**
 * DTOs mirroring the MySkoda Public API v1.3.0 `GET /api/v1/vehicles/{vin}` response.
 * Every field is nullable: the API omits parts the vehicle does not support and fields
 * with no usable value — a missing field means "unknown", never a specific value.
 */
data class VehicleResponseDto(
    @SerializedName("vehicle") val vehicle: VehicleDto?,
    @SerializedName("errors") val errors: List<VehicleErrorDto>?,
)

data class VehicleErrorDto(
    @SerializedName("type") val type: String?,
    @SerializedName("description") val description: String?,
)

data class VehicleDto(
    @SerializedName("vin") val vin: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("licensePlate") val licensePlate: String?,
    @SerializedName("renderUrl") val renderUrl: String?,
    @SerializedName("status") val status: VehicleStatusDto?,
    @SerializedName("fuelStatus") val fuelStatus: FuelStatusDto?,
    @SerializedName("odometer") val odometer: OdometerDto?,
    @SerializedName("parkingPosition") val parkingPosition: ParkingPositionDto?,
    @SerializedName("airConditioning") val airConditioning: AirConditioningDto?,
    @SerializedName("auxiliaryHeating") val auxiliaryHeating: AuxiliaryHeatingDto?,
    @SerializedName("activeVentilation") val activeVentilation: ActiveVentilationDto?,
    @SerializedName("charging") val charging: ChargingDto?,
    @SerializedName("chargingProfiles") val chargingProfiles: ChargingProfilesDto?,
    @SerializedName("operations") val operations: List<VehicleOperationDto>?,
)

data class VehicleStatusDto(
    @SerializedName("overall") val overall: OverallStatusDto?,
    @SerializedName("detail") val detail: StatusDetailDto?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class OverallStatusDto(
    @SerializedName("doorsLocked") val doorsLocked: String?,
    @SerializedName("locked") val locked: String?,
    @SerializedName("doors") val doors: String?,
    @SerializedName("windows") val windows: String?,
    @SerializedName("lights") val lights: String?,
    @SerializedName("reliableLockStatus") val reliableLockStatus: String?,
)

data class StatusDetailDto(
    @SerializedName("sunroof") val sunroof: String?,
    @SerializedName("trunk") val trunk: String?,
    @SerializedName("bonnet") val bonnet: String?,
)

data class OdometerDto(
    @SerializedName("mileageInKm") val mileageInKm: Long?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class FuelStatusDto(
    @SerializedName("carType") val carType: String?,
    @SerializedName("adBlueRange") val adBlueRange: Double?,
    @SerializedName("totalRangeInKm") val totalRangeInKm: Double?,
    @SerializedName("primaryEngineRange") val primaryEngineRange: EngineRangeDto?,
    @SerializedName("secondaryEngineRange") val secondaryEngineRange: EngineRangeDto?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class EngineRangeDto(
    @SerializedName("engineType") val engineType: String?,
    @SerializedName("currentSoCInPercent") val currentSoCInPercent: Double?,
    @SerializedName("currentFuelLevelInPercent") val currentFuelLevelInPercent: Double?,
    @SerializedName("remainingRangeInKm") val remainingRangeInKm: Double?,
)

data class ParkingPositionDto(
    @SerializedName("state") val state: String?,
    @SerializedName("gpsCoordinates") val gpsCoordinates: GpsCoordinatesDto?,
    @SerializedName("formattedAddress") val formattedAddress: String?,
)

data class GpsCoordinatesDto(
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?,
)

data class AirConditioningDto(
    @SerializedName("state") val state: String?,
    @SerializedName("targetTemperature") val targetTemperature: TargetTemperatureDto?,
    @SerializedName("estimatedReachOfTargetTemperatureAt") val estimatedReachOfTargetTemperatureAt: String?,
    @SerializedName("airConditioningWithoutExternalPower") val airConditioningWithoutExternalPower: Boolean?,
    @SerializedName("airConditioningAtUnlock") val airConditioningAtUnlock: Boolean?,
    @SerializedName("windowHeating") val windowHeating: WindowHeatingDto?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class TargetTemperatureDto(
    @SerializedName("value") val value: Double?,
    @SerializedName("unit") val unit: String?,
)

data class WindowHeatingDto(
    @SerializedName("enabled") val enabled: Boolean?,
    @SerializedName("front") val front: String?,
    @SerializedName("rear") val rear: String?,
)

data class AuxiliaryHeatingDto(
    @SerializedName("state") val state: String?,
    @SerializedName("startMode") val startMode: String?,
    @SerializedName("durationInSeconds") val durationInSeconds: Long?,
    @SerializedName("targetTemperature") val targetTemperature: TargetTemperatureDto?,
    @SerializedName("estimatedReachOfTargetTemperatureAt") val estimatedReachOfTargetTemperatureAt: String?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class ActiveVentilationDto(
    @SerializedName("state") val state: String?,
    @SerializedName("durationInSeconds") val durationInSeconds: Long?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class ChargingDto(
    @SerializedName("isVehicleInSavedLocation") val isVehicleInSavedLocation: Boolean?,
    @SerializedName("status") val status: ChargingStatusDto?,
    @SerializedName("settings") val settings: ChargingSettingsDto?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class ChargingStatusDto(
    @SerializedName("chargingRateInKilometersPerHour") val chargingRateInKilometersPerHour: Double?,
    @SerializedName("chargePowerInKw") val chargePowerInKw: Double?,
    @SerializedName("remainingTimeToFullyChargedInMinutes") val remainingTimeToFullyChargedInMinutes: Long?,
    @SerializedName("fullyChargedAt") val fullyChargedAt: String?,
    @SerializedName("state") val state: String?,
    @SerializedName("chargingErrorReason") val chargingErrorReason: String?,
    @SerializedName("chargeType") val chargeType: String?,
    @SerializedName("plugConnectionState") val plugConnectionState: String?,
    @SerializedName("plugLockState") val plugLockState: String?,
    @SerializedName("battery") val battery: BatteryStatusDto?,
)

data class BatteryStatusDto(
    @SerializedName("remainingCruisingRangeInMeters") val remainingCruisingRangeInMeters: Long?,
    @SerializedName("stateOfChargeInPercent") val stateOfChargeInPercent: Int?,
)

data class ChargingSettingsDto(
    @SerializedName("targetStateOfChargeInPercent") val targetStateOfChargeInPercent: Int?,
    @SerializedName("batteryCareModeTargetValueInPercent") val batteryCareModeTargetValueInPercent: Int?,
    @SerializedName("preferredChargeMode") val preferredChargeMode: String?,
    @SerializedName("availableChargeModes") val availableChargeModes: List<String>?,
    @SerializedName("chargingCareMode") val chargingCareMode: String?,
    @SerializedName("autoUnlockPlugWhenCharged") val autoUnlockPlugWhenCharged: String?,
    @SerializedName("maxChargeCurrentAc") val maxChargeCurrentAc: String?,
    @SerializedName("maxChargeCurrentAcAmpere") val maxChargeCurrentAcAmpere: Int?,
)

data class ChargingProfilesDto(
    @SerializedName("profiles") val profiles: List<ChargingProfileDto>?,
    @SerializedName("currentVehiclePositionProfile") val currentVehiclePositionProfile: CurrentPositionProfileDto?,
    @SerializedName("carCapturedTimestamp") val carCapturedTimestamp: String?,
)

data class ChargingProfileDto(
    @SerializedName("id") val id: Int?,
    @SerializedName("name") val name: String?,
    @SerializedName("settings") val settings: ChargingProfileSettingsDto?,
    @SerializedName("preferredChargingTimes") val preferredChargingTimes: List<ChargingTimeDto>?,
    @SerializedName("timers") val timers: List<TimerDto>?,
)

data class CurrentPositionProfileDto(
    @SerializedName("id") val id: Int?,
    @SerializedName("name") val name: String?,
    @SerializedName("targetStateOfChargeInPercent") val targetStateOfChargeInPercent: Int?,
    @SerializedName("nextChargingTime") val nextChargingTime: String?,
)

data class ChargingProfileSettingsDto(
    @SerializedName("maxChargingCurrent") val maxChargingCurrent: String?,
    @SerializedName("minBatteryStateOfCharge") val minBatteryStateOfCharge: MinBatterySocDto?,
    @SerializedName("targetStateOfChargeInPercent") val targetStateOfChargeInPercent: Int?,
    @SerializedName("autoUnlockPlugWhenCharged") val autoUnlockPlugWhenCharged: String?,
)

data class MinBatterySocDto(
    @SerializedName("enabled") val enabled: Boolean?,
    @SerializedName("minimumBatteryStateOfChargeInPercent") val minimumBatteryStateOfChargeInPercent: Int?,
)

data class ChargingTimeDto(
    @SerializedName("id") val id: Int?,
    @SerializedName("enabled") val enabled: Boolean?,
    @SerializedName("startTime") val startTime: String?,
    @SerializedName("endTime") val endTime: String?,
)

data class TimerDto(
    @SerializedName("id") val id: Int?,
    @SerializedName("enabled") val enabled: Boolean?,
    @SerializedName("time") val time: String?,
    @SerializedName("type") val type: String?,
    @SerializedName("oneOffDay") val oneOffDay: String?,
    @SerializedName("recurringOn") val recurringOn: List<String>?,
)

data class VehicleOperationDto(
    @SerializedName("name") val name: String?,
    @SerializedName("vehicleDependentParameters") val vehicleDependentParameters: List<DependentParameterDto>?,
    @SerializedName("requiresSpin") val requiresSpin: Boolean?,
)

data class DependentParameterDto(
    @SerializedName("name") val name: String?,
)
