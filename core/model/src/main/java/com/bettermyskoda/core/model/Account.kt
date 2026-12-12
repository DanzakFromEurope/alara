package com.bettermyskoda.core.model

/**
 * One MySkoda account. The API key itself is NOT stored here - it lives in the
 * encrypted keystore, keyed by [id].
 *
 * The API rate limit is per API key, and a key is bound to exactly one VIN, so the
 * bucket is effectively per car. The limit value may change without notice - [quota]
 * always reflects the latest `RateLimit-*` response headers seen for this key.
 */
data class Account(
    val id: String,
    val label: String,
    val vehicleVins: List<String>,
    val createdAtEpochMs: Long,
    val keyExpiresAtEpochMs: Long? = null,
    val quota: RateLimitInfo? = null,
)
