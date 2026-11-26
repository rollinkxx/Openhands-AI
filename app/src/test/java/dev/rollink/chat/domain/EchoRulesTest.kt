package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoRulesTest {

    private val now = 1_764_000_000_000L

    private fun local(text: String, at: Long = now - 1_000, state: SendState = SendState.SENT) =
        ChatMessage(id = "local-1", text = text, mine = true, timestampMs = at, state = state)

    private fun server(text: String, at: Long, mine: Boolean = true) =
        ChatMessage(id = "srv-1", text = text, mine = mine, timestampMs = at)

    @Test
    fun `the server copy of a just sent message is an echo`() {
        val copy = server("halo agen", at = now - 500)
        assertTrue(EchoRules.isEchoedLocally(local("halo agen"), listOf(copy)))
    }

    @Test
    fun `an agent message with the same text is not an echo`() {
        // The bug this prevents: the user sends "ok", the agent had already said "ok", and the
        // user's own bubble vanished from the transcript.
        val agent = server("ok", at = now - 3_600_000, mine = false)
        assertFalse(EchoRules.isEchoedLocally(local("ok"), listOf(agent)))
    }

    @Test
    fun `an old identical text is a new message, not an echo`() {
        val copy = server("lanjut", at = now - 5 * 60 * 60 * 1000L)
        assertFalse(EchoRules.isEchoedLocally(local("lanjut"), listOf(copy)))
    }

    @Test
    fun `a recent local row with no server copy is never an echo`() {
        assertFalse(EchoRules.isEchoedLocally(local("belum terkirim"), emptyList()))
    }

    @Test
    fun `sending and failed rows are not treated as echoes`() {
        val copy = server("tes", at = now - 200)
        assertFalse(EchoRules.isEchoedLocally(local("tes", state = SendState.SENDING), listOf(copy)))
        assertFalse(EchoRules.isEchoedLocally(local("tes", state = SendState.FAILED), listOf(copy)))
    }

    @Test
    fun `server rows are never echoes of themselves`() {
        val rows = listOf(server("halo", at = now), server("halo", at = now))
        assertTrue(EchoRules.staleLocalCopies(rows).isEmpty())
    }

    @Test
    fun `stale copies lists only the delivered local duplicate`() {
        val messages = listOf(
            local("halo", at = now - 1_000),
            server("halo", at = now - 800),
            local("pesan lain", at = now - 1_000),
        )
        assertEquals(listOf("local-1"), EchoRules.staleLocalCopies(messages).map { it.id })
    }

    @Test
    fun `whitespace around the text does not hide the match`() {
        val copy = server("  halo  ", at = now - 500)
        assertTrue(EchoRules.isEchoedLocally(local("halo "), listOf(copy)))
    }
}
