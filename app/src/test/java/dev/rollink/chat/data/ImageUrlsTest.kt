package dev.rollink.chat.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageUrlsTest {
    private val conversation = "https://agent.example.com/api/conversations/c-1"

    @Test
    fun `data urls are left untouched`() {
        val raw = "data:image/png;base64,AAAA"
        assertEquals(raw, ImageUrls.resolve(raw, conversation))
    }

    @Test
    fun `localhost screenshots move to the conversation host`() {
        assertEquals(
            "https://agent.example.com/api/conversations/c-1/files/shot.png",
            ImageUrls.resolve(
                "http://localhost:3000/api/conversations/c-1/files/shot.png",
                conversation,
            ),
        )
    }

    @Test
    fun `relative paths resolve against the conversation host`() {
        assertEquals(
            "https://agent.example.com/api/conversations/c-1/files/shot.png",
            ImageUrls.resolve("/api/conversations/c-1/files/shot.png", conversation),
        )
    }

    @Test
    fun `third party images keep their own host`() {
        val raw = "https://cdn.example.net/shot.png"
        assertEquals(raw, ImageUrls.resolve(raw, conversation))
    }

    @Test
    fun `malformed hosts are rejected before Coil sees them`() {
        assertNull(ImageUrls.resolveOrNull("https://.../shot.png", conversation))
        assertNull(ImageUrls.resolveOrNull("https://bad host/shot.png", conversation))
    }

    @Test
    fun `valid absolute images are canonicalized`() {
        assertEquals(
            "https://cdn.example.net/shot.png",
            ImageUrls.resolveOrNull("https://CDN.example.net/shot.png", conversation),
        )
    }

    @Test
    fun `data urls pass the safe resolver`() {
        val raw = "data:image/png;base64,AAAA"
        assertEquals(raw, ImageUrls.resolveOrNull(raw, conversation))
    }

    @Test
    fun `the session key is only sent to the conversation host`() {
        assertEquals(
            "secret",
            ImageUrls.sessionKeyFor(
                "https://agent.example.com/api/conversations/c-1/files/shot.png",
                conversation,
                "secret",
            ),
        )
        assertNull(
            ImageUrls.sessionKeyFor(
                "https://cdn.example.net/shot.png",
                conversation,
                "secret",
            ),
        )
    }
}
