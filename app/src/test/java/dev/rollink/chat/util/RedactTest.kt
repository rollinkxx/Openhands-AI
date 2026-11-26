package dev.rollink.chat.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactTest {

    @Test
    fun `bearer tokens are removed`() {
        val out = Redact.text("Authorization: Bearer pat_abc123def456ghi789")
        assertFalse(out.contains("pat_abc123def456ghi789"))
        assertTrue(out.contains("Bearer [redacted]"))
    }

    @Test
    fun `api keys and jwts are removed`() {
        val key = Redact.text("token=ghp_abcdefghijklmnop1234")
        val jwt = Redact.text("id_token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.c2lnbmF0dXJlLXZhbHVl")
        assertFalse(key.contains("ghp_abcdefghijklmnop1234"))
        assertFalse(jwt.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(key.contains("[redacted-key]"))
        assertTrue(jwt.contains("[redacted-jwt]"))
    }

    @Test
    fun `email addresses are removed`() {
        val out = Redact.text("pemilik: rollinkxx@gmail.com menulis")
        assertFalse(out.contains("rollinkxx@gmail.com"))
        assertTrue(out.contains("[redacted-email]"))
    }

    @Test
    fun `long opaque blobs are removed`() {
        val blob = "A".repeat(48)
        val out = Redact.text("sig=$blob")
        assertFalse(out.contains(blob))
        assertTrue(out.contains("[redacted-blob]"))
    }

    @Test
    fun `ordinary sentences survive untouched`() {
        val line = "E Sync: gagal menyambung {status=503 percobaan=2}"
        assertEquals(line, Redact.text(line))
    }

    @Test
    fun `short words that merely start like a key are left alone`() {
        assertEquals("skip the task", Redact.text("skip the task"))
    }
}
