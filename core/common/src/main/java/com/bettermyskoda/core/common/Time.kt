package com.bettermyskoda.core.common

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Parses the `X-API-Key-Expires-At` header value (ISO-8601 or epoch seconds/millis) to epoch ms. */
fun parseEpochMs(value: String): Long? {
    val trimmed = value.trim()
    trimmed.toLongOrNull()?.let { numeric ->
        // Heuristic: values before ~2001 in ms are epoch seconds.
        return if (numeric > 10_000_000_000L) numeric else numeric * 1000L
    }
    return runCatching { Instant.parse(trimmed).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        .getOrNull()
}

fun formatEpochMs(epochMs: Long, pattern: String = "d MMM yyyy"): String =
    DateTimeFormatter.ofPattern(pattern)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))
