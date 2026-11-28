package dev.rollink.chat.data

import dev.rollink.chat.domain.RateLimitKind
import dev.rollink.chat.domain.RateLimitState

/**
 * Turns a refused HTTP answer into typed quota information. The body is untrusted and may
 * echo request details, so only a bounded, secret-free summary is kept.
 */
object RateLimitParser {
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val MAX_MESSAGE = 200

    /** 13+ digits is an epoch in milliseconds, not seconds. */
    private const val EPOCH_MILLIS_THRESHOLD = 100_000_000_000L
    private const val MILLIS_PER_SECOND = 1_000L
    private val QUOTA_HINTS = listOf(
        "quota",
        "credit",
        "insufficient",
        "out of budget",
        "billing",
        "rate limit",
        "too many requests",
        "exceeded",
    )
    private val DETAIL = Regex(""""(?:detail|message|error)"\s*:\s*"([^"]{1,300})"""")
    private val RETRY_SECONDS = Regex(""""(?:retry_after|retry_after_seconds)"\s*:\s*(\d{1,9})""")
    private val RESET_AT = Regex(""""(?:reset_at|reset_at_ms|resets_at)"\s*:\s*"?(\d{10,14})"?""")
    private val RESETS_IN = Regex(""""(?:resets_in|reset_in|retry_after_ms)"\s*:\s*(\d{1,12})""")

    /** True for a 429 or for any answer whose body clearly reports an exhausted quota. */
    fun isRateLimited(result: ApiResult.Http): Boolean =
        result.code == HTTP_TOO_MANY_REQUESTS || looksLikeQuota(result.body)

    fun parse(result: ApiResult.Http, nowMs: Long): RateLimitState {
        val body = result.body
        val kind = when {
            result.code != HTTP_TOO_MANY_REQUESTS && looksLikeQuota(body) -> RateLimitKind.QUOTA_EXCEEDED
            body.contains("quota", ignoreCase = true) || body.contains("credit", ignoreCase = true) ->
                RateLimitKind.QUOTA_EXCEEDED
            else -> RateLimitKind.RATE_LIMITED
        }
        val retryAfterMs = result.retryAfter
            ?.let { ApiClient.retryAfterDelayMs(it, nowMs) }
            ?: RETRY_SECONDS.find(body)?.groupValues?.get(1)?.toLongOrNull()
                ?.let { it * MILLIS_PER_SECOND }
            ?: RESETS_IN.find(body)?.groupValues?.get(1)?.toLongOrNull()
        val resetAtMs = result.rateLimitResetMs
            ?: RESET_AT.find(body)?.groupValues?.get(1)?.toLongOrNull()?.let { raw ->
                if (raw >= EPOCH_MILLIS_THRESHOLD) raw else raw * MILLIS_PER_SECOND
            }
        return RateLimitState(
            kind = kind,
            message = message(result, kind),
            httpCode = result.code,
            retryAfterMs = retryAfterMs,
            resetAtMs = resetAtMs,
            remaining = result.rateLimitRemaining,
            limit = result.rateLimitLimit,
            atMs = nowMs,
        )
    }

    /** A clear, bounded message even when the server sent no body at all. */
    fun message(result: ApiResult.Http, kind: RateLimitKind): String {
        val detail = DETAIL.find(result.body)?.groupValues?.get(1)
            ?.replace('\\', ' ')
            ?.trim()
            ?.take(MAX_MESSAGE)
            ?.takeIf { it.isNotBlank() }
        if (detail != null) return detail
        return when (kind) {
            RateLimitKind.QUOTA_EXCEEDED -> "Kuota akun habis. Coba lagi setelah kuota direset."
            RateLimitKind.RATE_LIMITED -> "Batas permintaan tercapai. Coba lagi sebentar lagi."
            RateLimitKind.UNKNOWN -> "Server menolak permintaan (HTTP ${result.code})."
        }
    }

    private fun looksLikeQuota(body: String): Boolean = QUOTA_HINTS.any { body.contains(it, ignoreCase = true) }
}
