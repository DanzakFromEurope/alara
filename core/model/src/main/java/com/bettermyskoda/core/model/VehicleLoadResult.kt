package com.bettermyskoda.core.model

sealed interface VehicleLoadResult {
    val vin: String
    val accountId: String

    data class Success(
        override val vin: String,
        override val accountId: String,
        val info: VehicleInfo,
    ) : VehicleLoadResult

    data class Failure(
        override val vin: String,
        override val accountId: String,
        val error: ApiException,
    ) : VehicleLoadResult

    /** Quota for this VIN is exhausted; [info] (if any) comes from the local cache. */
    data class RateLimited(
        override val vin: String,
        override val accountId: String,
        val quota: RateLimitInfo?,
        val info: VehicleInfo?,
    ) : VehicleLoadResult
}
