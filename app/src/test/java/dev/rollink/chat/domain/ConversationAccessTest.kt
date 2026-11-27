package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationAccessTest {

    private val owned = listOf("c-1", "c-2")

    @Test
    fun `an id the account owns is accepted`() {
        assertEquals("c-1", ConversationAccess.resolve("c-1", owned, sessionReady = true))
    }

    @Test
    fun `a foreign id is refused while the account owns other conversations`() {
        assertNull(ConversationAccess.resolve("c-evil", owned, sessionReady = true))
    }

    @Test
    fun `a foreign id is refused when the account owns nothing`() {
        // An empty list is authoritative: an account without conversations owns no ids, so an
        // intent id must not be waved through just because there was nothing to compare with.
        assertNull(ConversationAccess.resolve("c-evil", emptyList(), sessionReady = true))
    }

    @Test
    fun `an id that arrives before the session is ready is kept for a later check`() {
        assertEquals("c-7", ConversationAccess.resolve("c-7", emptyList(), sessionReady = false))
        assertNull(ConversationAccess.resolve("   ", emptyList(), sessionReady = false))
    }

    @Test
    fun `missing and blank ids are ignored`() {
        assertNull(ConversationAccess.resolve(null, owned, sessionReady = true))
        assertNull(ConversationAccess.resolve("", owned, sessionReady = true))
        assertNull(ConversationAccess.resolve("   ", owned, sessionReady = true))
    }

    @Test
    fun `ownership is an exact match`() {
        assertNull(ConversationAccess.resolve("c-1 ", owned, sessionReady = true))
        assertNull(ConversationAccess.resolve("C-1", owned, sessionReady = true))
        assertNull(ConversationAccess.resolve("c-", owned, sessionReady = true))
    }
}
