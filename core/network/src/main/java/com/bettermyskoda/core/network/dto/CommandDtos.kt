package com.bettermyskoda.core.network.dto

import com.google.gson.annotations.SerializedName

/**
 * Request bodies for the command endpoints (POST/PUT under
 * `/api/v1/vehicles/{vin}/...`). Null fields are omitted from the JSON, so a field
 * the vehicle doesn't expect (per its `vehicleDependentParameters`) is simply not sent.
 */
data class ChargingCurrentRequest(
    @SerializedName("chargingCurrent") val chargingCurrent: String? = null,
    @SerializedName("maxChargingCurrentAmpere") val maxChargingCurrentAmpere: Int? = null,
)

data class ChargingLimitRequest(
    @SerializedName("targetStateOfChargeInPercent") val targetStateOfChargeInPercent: Int,
)

data class ChargeModeRequest(
    @SerializedName("chargeMode") val chargeMode: String,
)

data class TargetTemperatureRequest(
    @SerializedName("value") val value: Double,
    @SerializedName("unit") val unit: String = "CELSIUS",
)

data class StartAirConditioningRequest(
    @SerializedName("targetTemperature") val targetTemperature: TargetTemperatureRequest,
    @SerializedName("airConditioningWithoutExternalPower") val airConditioningWithoutExternalPower: Boolean? = null,
)

data class StartAuxiliaryHeatingRequest(
    @SerializedName("targetTemperature") val targetTemperature: TargetTemperatureRequest? = null,
    @SerializedName("spin") val spin: String? = null,
    @SerializedName("durationInSeconds") val durationInSeconds: Int? = null,
    @SerializedName("startMode") val startMode: String? = null,
)
