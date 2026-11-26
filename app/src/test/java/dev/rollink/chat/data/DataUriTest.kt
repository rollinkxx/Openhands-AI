package dev.rollink.chat.data

import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataUriTest {
    @Test
    fun `base64 image data uris decode to bytes`() {
        val bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47)
        val uri = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes)
        val decoded = DataUri.decode(uri)
        assertEquals("image/png", decoded?.mimeType)
        assertArrayEquals(bytes, decoded?.bytes)
    }

    @Test
    fun `url safe base64 is accepted`() {
        val bytes = byteArrayOf(0xfb.toByte(), 0xff.toByte(), 0xbf.toByte())
        val uri = "data:image/png;base64," + Base64.getUrlEncoder().encodeToString(bytes)
        assertArrayEquals(bytes, DataUri.decode(uri)?.bytes)
    }

    @Test
    fun `non image data uris are ignored`() {
        assertNull(DataUri.decode("data:text/plain;base64,AAAA"))
    }

    @Test
    fun `oversized payloads are rejected before decoding`() {
        val payload = "A".repeat(DataUri.MAX_ENCODED_CHARS + 1)
        assertNull(DataUri.decode("data:image/png;base64,$payload"))
    }
}
