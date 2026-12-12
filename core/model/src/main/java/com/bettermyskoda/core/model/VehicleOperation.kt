package com.bettermyskoda.core.model

/**
 * A remote operation the vehicle reports as supported (from the `operations` list of
 * `GET /api/v1/vehicles/{vin}`). [name] matches the `operationId` of the corresponding
 * command endpoint, e.g. `startAuxiliaryHeating`.
 */
data class VehicleOperation(
    val name: String,
    /** True when the start command requires the car's S-PIN in the request body. */
    val requiresSpin: Boolean = false,
    /**
     * Operation-specific request fields this particular vehicle expects, e.g.
     * `maxChargingCurrentAmpere` for `setChargingCurrent` or `startMode` for
     * `startAuxiliaryHeating`.
     */
    val dependentParameters: List<String> = emptyList(),
) {
    fun hasDependentParameter(name: String): Boolean = name in dependentParameters
}
