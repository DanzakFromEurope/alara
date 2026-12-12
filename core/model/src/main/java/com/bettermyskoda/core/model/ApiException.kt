package com.bettermyskoda.core.model

/**
 * Error returned by the MySkoda Public API. [problemType] is the RFC 9457 problem
 * `type` (e.g. `api-key-expired`), compared with [ProblemTypes].
 */
class ApiException(
    val status: Int,
    val problemType: String?,
    message: String,
    /** Quota headers of the failed response, when present (e.g. on 429). */
    val rateLimit: RateLimitInfo? = null,
) : Exception(message) {

    fun hasProblemType(type: String): Boolean = problemType?.endsWith(type) == true
}

object ProblemTypes {
    const val API_KEY_EXPIRED = "api-key-expired"
    const val API_KEY_NOT_AUTHORIZED = "api-key-not-authorized"
    const val OPERATION_NOT_AUTHORIZED = "operation-not-authorized"
    const val OPERATION_NOT_SUPPORTED = "operation-not-supported"
    const val OPERATION_DISABLED = "operation-disabled"
    const val RATE_LIMIT_EXCEEDED = "rate-limit-exceeded"
    const val VEHICLE_NOT_ACCEPTING_REQUESTS = "vehicle-not-accepting-requests"
}

/** Maps an API error to a message that makes sense to the user in a snackbar. */
fun ApiException.toUserMessage(): String = when {
    hasProblemType(ProblemTypes.OPERATION_NOT_SUPPORTED) -> "This car doesn't support that right now"
    hasProblemType(ProblemTypes.OPERATION_DISABLED) -> "This function is disabled in the car"
    hasProblemType(ProblemTypes.OPERATION_NOT_AUTHORIZED) -> "This API key isn't authorized for that command"
    hasProblemType(ProblemTypes.VEHICLE_NOT_ACCEPTING_REQUESTS) -> "The car isn't accepting commands right now"
    hasProblemType(ProblemTypes.RATE_LIMIT_EXCEEDED) -> "API quota exhausted — try again after the reset"
    hasProblemType(ProblemTypes.API_KEY_EXPIRED) -> "API key expired — create a new one in the MySkoda app"
    hasProblemType(ProblemTypes.API_KEY_NOT_AUTHORIZED) -> "API key doesn't cover this VIN — check it in the MySkoda app"
    status == 401 -> "API key rejected — check it in the MySkoda app"
    status == 404 -> "Vehicle not found for this API key"
    status == 429 -> "The car is busy — try again in a moment"
    status >= 500 -> "Skoda servers had an error — try again later"
    else -> message ?: "Command failed (HTTP $status)"
}
