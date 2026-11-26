package dev.rollink.chat

import dev.rollink.chat.util.Initials
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun `single word uses first letter`() {
        assertEquals("O", Initials.of("OpenHands"))
    }

    @Test
    fun `two words use both initials`() {
        assertEquals("OH", Initials.of("Open Hands"))
        assertEquals("AR", Initials.of("  agen   rollink "))
    }

    @Test
    fun `three words stop at two`() {
        assertEquals("AB", Initials.of("a b c"))
    }

    @Test
    fun `blank name falls back to question mark`() {
        assertEquals("?", Initials.of(""))
        assertEquals("?", Initials.of("   "))
    }
}
