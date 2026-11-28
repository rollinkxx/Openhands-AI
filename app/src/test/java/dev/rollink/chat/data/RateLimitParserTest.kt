package dev.rollink.chat.data

import dev.rollink.chat.domain.RateLimitKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitParserTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `a plain 429 is a typed rate limit error`() {
        val result = ApiResult.Http(code = 429, body = "")

        assertTrue(RateLimitParser.isRateLimited(result))
        val info = RateLimitParser.parse(result, now)
        assertEquals(RateLimitKind.RATE_LIMITED, info.kind)
        assertEquals(429, info.httpCode)
        assertTrue(info.message.isNotBlank())
        assertNull(info.retryAfterMs)
    }

    @Test
    fun `retry after and remaining headers are exposed`() {
        val result = ApiResult.Http(
            code = 429,
            body = """{"detail":"slow down"}""",
            retryAfter = "5",
            rateLimitRemaining = 0,
            rateLimitResetMs = 1_700_000_300_000L,
            rateLimitLimit = 100,
        )

        val info = RateLimitParser.parse(result, now)

        assertEquals(5_000L, info.retryAfterMs)
        assertEquals(0, info.remaining)
        assertEquals(100, info.limit)
        assertEquals(1_700_000_300_000L, info.resetAtMs)
        assertEquals("slow down", info.message)
    }

    @Test
    fun `a quota body is classified as an exhausted quota`() {
        val result = ApiResult.Http(
            code = 402,
            body = """{"detail":"quota exceeded for this account","retry_after":30}""",
        )

        assertTrue(RateLimitParser.isRateLimited(result))
        val info = RateLimitParser.parse(result, now)
        assertEquals(RateLimitKind.QUOTA_EXCEEDED, info.kind)
        assertEquals(30_000L, info.retryAfterMs)
    }

    @Test
    fun `a non quota http error is not reported as rate limiting`() {
        val result = ApiResult.Http(code = 500, body = """{"detail":"boom"}""")

        assertTrue(!RateLimitParser.isRateLimited(result))
    }

    @Test
    fun `an oversized detail is bounded`() {
        val body = """{"detail":"""" + "x".repeat(1_000) + """"}"""

        val info = RateLimitParser.parse(ApiResult.Http(429, body), now)

        assertTrue("message must be bounded: ${info.message.length}", info.message.length <= 200)
    }
}
