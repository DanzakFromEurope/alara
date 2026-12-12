package com.bettermyskoda.core.model

/**
 * A remote command to send to one vehicle. Maps 1:1 to the command endpoints of the
 * MySkoda Public API (operation id = [operationName]).
 */
sealed interface VehicleCommand {

    /** The `operations[].name` value of the vehicle this command maps to. */
    fun operationName(): String

    /** Short human-readable label for snackbars, e.g. "Start charging". */
    fun label(): String

    data object StartCharging : VehicleCommand {
        override fun operationName() = "startCharging"
        override fun label() = "Start charging"
    }

    data object StopCharging : VehicleCommand {
        override fun operationName() = "stopCharging"
        override fun label() = "Stop charging"
    }

    /**
     * Sets the charging current. Exactly one of the two fields is sent, depending on
     * what the vehicle lists in its `vehicleDependentParameters`:
     * `maxChargingCurrentAmpere` (5/10/13/32) or `chargingCurrent` (REDUCED/MAXIMUM).
     */
    data class SetChargingCurrent(
        val chargingCurrent: String? = null,
        val maxChargingCurrentAmpere: Int? = null,
    ) : VehicleCommand {
        override fun operationName() = "setChargingCurrent"
        override fun label() = "Set charging current"
    }

    data class SetChargingLimit(val targetSocInPercent: Int) : VehicleCommand {
        override fun operationName() = "setChargingLimit"
        override fun label() = "Set charge limit to $targetSocInPercent%"
    }

    data class SetChargeMode(val chargeMode: String) : VehicleCommand {
        override fun operationName() = "setChargeMode"
        override fun label() = "Set charge mode"
    }

    /** Replaces a charging profile, changing only its target SoC (other fields are sent back unchanged). */
    data class SetChargingProfileTargetSoc(val profileId: Long, val targetSocInPercent: Int) : VehicleCommand {
        override fun operationName() = "updateChargingProfile"
        override fun label() = "Set profile target to $targetSocInPercent%"
    }

    data class StartAirConditioning(
        val targetTemperatureCelsius: Double,
        val withoutExternalPower: Boolean? = null,
    ) : VehicleCommand {
        override fun operationName() = "startAirConditioning"
        override fun label() = "Start air conditioning"
    }

    data object StopAirConditioning : VehicleCommand {
        override fun operationName() = "stopAirConditioning"
        override fun label() = "Stop air conditioning"
    }

    /**
     * [spin] is the car's S-PIN, required when the vehicle's `startAuxiliaryHeating`
     * operation has `requiresSpin = true`. It is only held in memory for the request
     * and never persisted.
     */
    data class StartAuxiliaryHeating(
        val targetTemperatureCelsius: Double? = null,
        val durationInSeconds: Int? = null,
        val startMode: String? = null,
        val spin: String? = null,
    ) : VehicleCommand {
        override fun operationName() = "startAuxiliaryHeating"
        override fun label() = "Start auxiliary heating"
    }

    data object StopAuxiliaryHeating : VehicleCommand {
        override fun operationName() = "stopAuxiliaryHeating"
        override fun label() = "Stop auxiliary heating"
    }

    data object StartActiveVentilation : VehicleCommand {
        override fun operationName() = "startActiveVentilation"
        override fun label() = "Start ventilation"
    }

    data object StopActiveVentilation : VehicleCommand {
        override fun operationName() = "stopActiveVentilation"
        override fun label() = "Stop ventilation"
    }
}

/** Result of [com.bettermyskoda.core.data.VehicleRepository.sendCommand]. */
sealed interface CommandOutcome {
    /** The API accepted the command (HTTP 202); the car applies it asynchronously. */
    data object Accepted : CommandOutcome

    /** The API rejected the command; [error] carries the problem+json details. */
    data class Rejected(val error: ApiException) : CommandOutcome
}
