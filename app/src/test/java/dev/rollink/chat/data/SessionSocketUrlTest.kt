package dev.rollink.chat.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionSocketUrlTest {

    @Test
    fun `socket url keeps the api prefix and conversation id`() {
        assertEquals(
            "https://app.all-hands.dev/sockets/session/abc-123",
            SessionSocket.socketUrl("https://app.all-hands.dev/api/conversations/abc-123", "abc-123", null),
        )
    }

    @Test
    fun `socket url keeps nested deployments`() {
        assertEquals(
            "https://host.example/tenant-7/sockets/session/abc",
            SessionSocket.socketUrl("https://host.example/tenant-7/api/conversations/abc", "abc", null),
        )
    }

    @Test
    fun `after seq is forwarded as query`() {
        assertEquals(
            "https://app.all-hands.dev/sockets/session/abc?after_seq=42",
            SessionSocket.socketUrl("https://app.all-hands.dev/api/conversations/abc", "abc", 42),
        )
    }

    @Test
    fun `unknown url shape is rejected`() {
        assertNull(SessionSocket.socketUrl("https://app.all-hands.dev/health", "abc", null))
    }

    @Test
    fun `malformed host is rejected before OkHttp`() {
        assertNull(SessionSocket.socketUrl("https://.../api/conversations/abc", "abc", null))
    }
}
