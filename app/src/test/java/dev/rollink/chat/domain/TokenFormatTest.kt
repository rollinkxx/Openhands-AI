package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TokenFormatTest {

    @Test
    fun `token counts use compact units`() {
        assertEquals("0", formatTokenCount(0))
        assertEquals("999", formatTokenCount(999))
        assertEquals("1.0k", formatTokenCount(1_000))
        assertEquals("213.4k", formatTokenCount(213_400))
        assertEquals("1.0M", formatTokenCount(1_000_000))
    }

    @Test
    fun `context percentage is rounded and clamped`() {
        assertEquals(21, contextPercent(213_400, 1_000_000))
        assertEquals(100, contextPercent(2_000_000, 1_000_000))
        assertEquals(0, contextPercent(0, 1_000_000))
        assertNull(contextPercent(10, 0))
    }
}
