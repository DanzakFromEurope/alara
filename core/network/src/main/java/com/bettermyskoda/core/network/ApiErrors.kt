package com.bettermyskoda.core.network

import com.bettermyskoda.core.model.ApiException
import com.bettermyskoda.core.model.RateLimitInfo
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import retrofit2.Response

/**
 * Executes a Retrofit call, returning the successful [Response] (so headers stay
 * accessible) or throwing an [ApiException] parsed from the problem+json error body.
 */
object ApiErrors {

    private val gson = Gson()

    suspend fun <T> call(block: suspend () -> Response<T>): Response<T> {
        val response = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException(-1, null, e.message ?: "Network error")
        }
        if (response.isSuccessful) return response
        val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val problem = errorBody?.let {
            runCatching { gson.fromJson(it, ProblemDto::class.java) }.getOrNull()
        }
        // Keep the quota headers even on errors (a 429 reports remaining=0), so the
        // caller can record the exhausted quota and stop calling until the reset.
        val headers = response.headers()
        val rateLimit = listOf("RateLimit-Limit", "RateLimit-Remaining", "RateLimit-Reset")
            .map { headers[it] }
            .let { (limit, remaining, reset) ->
                val l = limit?.toIntOrNull()
                val r = remaining?.toIntOrNull()
                val s = reset?.toLongOrNull()
                if (l != null && r != null && s != null) {
                    RateLimitInfo.fromHeaders(l, r, s, System.currentTimeMillis())
                } else {
                    null
                }
            }
        throw ApiException(
            status = response.code(),
            problemType = problem?.type,
            message = problem?.detail ?: problem?.title ?: "HTTP ${response.code()}",
            rateLimit = rateLimit,
        )
    }

    private data class ProblemDto(
        val type: String?,
        val title: String?,
        val status: Int?,
        val detail: String?,
    )
}
