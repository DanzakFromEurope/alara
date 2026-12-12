package com.bettermyskoda.core.model

/**
 * Basic vehicle information (the `info` part of the MySkoda Public API response).
 */
data class VehicleInfo(
    val vin: String,
    val name: String?,
    val licensePlate: String?,
    val renderUrl: String?,
    val accountId: String,
    val fetchedAtEpochMs: Long,
)
