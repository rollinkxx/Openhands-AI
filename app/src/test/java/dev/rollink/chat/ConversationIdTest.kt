package dev.rollink.chat

import dev.rollink.chat.domain.ConversationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ConversationIdTest {

    @Test
    fun `derivation is stable for the same user and profile`() {
        val first = ConversationId.derive("user-1", "profile-a")
        val second = ConversationId.derive("user-1", "profile-a")
        assertEquals(first, second)
    }

    @Test
    fun `different users never share a conversation`() {
        assertNotEquals(
            ConversationId.derive("user-1", "profile-a"),
            ConversationId.derive("user-2", "profile-a"),
        )
    }

    @Test
    fun `different profiles of the same user never share a conversation`() {
        assertNotEquals(
            ConversationId.derive("user-1", "profile-a"),
            ConversationId.derive("user-1", "profile-b"),
        )
    }

    @Test
    fun `derived id is a valid uuid`() {
        val id = ConversationId.derive("user-1", "profile-a")
        assertEquals(id, UUID.fromString(id).toString())
    }

    @Test
    fun `namespace prefix prevents ambiguity between fields`() {
        // "ab" + "c" must not collide with "a" + "bc"
        assertNotEquals(
            ConversationId.derive("ab", "c"),
            ConversationId.derive("a", "bc"),
        )
        assertTrue(ConversationId.derive("", "").isNotBlank())
    }
}
