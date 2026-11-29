package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentPulseTest {

    private fun meta(id: String = "c-1", execution: String? = null, sandbox: String? = null) =
        ConversationMeta(id = id, executionStatus = execution, sandboxStatus = sandbox)

    @Test
    fun `running and queued conversations are working`() {
        assertEquals(PulseState.WORKING, pulseState(meta(execution = "running")))
        assertEquals(PulseState.WORKING, pulseState(meta(execution = "queued")))
        assertEquals(PulseState.WORKING, pulseState(meta(sandbox = "STARTING")))
    }

    @Test
    fun `confirmation and stuck conversations need the user`() {
        assertEquals(PulseState.NEEDS_YOU, pulseState(meta(execution = "waiting_for_confirmation")))
        assertEquals(PulseState.NEEDS_YOU, pulseState(meta(execution = "awaiting_user")))
        assertEquals(PulseState.NEEDS_YOU, pulseState(meta(execution = "stuck")))
    }

    @Test
    fun `paused outranks stale work but never hides user action or an error`() {
        assertEquals(PulseState.PAUSED, pulseState(meta(execution = "running", sandbox = "PAUSED")))
        assertEquals(PulseState.PAUSED, pulseState(meta(execution = "finished", sandbox = "PAUSED")))
        assertEquals(
            PulseState.NEEDS_YOU,
            pulseState(meta(execution = "waiting_for_confirmation", sandbox = "PAUSED")),
        )
        assertEquals(PulseState.ERROR, pulseState(meta(execution = "error", sandbox = "PAUSED")))
    }

    @Test
    fun `errors and finished states are distinct`() {
        assertEquals(PulseState.ERROR, pulseState(meta(execution = "error")))
        assertEquals(PulseState.ERROR, pulseState(meta(sandbox = "ERROR")))
        assertEquals(PulseState.DONE, pulseState(meta(execution = "finished")))
        assertEquals(PulseState.IDLE, pulseState(meta(execution = "idle")))
        assertEquals(PulseState.IDLE, pulseState(meta()))
    }

    @Test
    fun `counts group every row exactly once`() {
        val counts = pulseCounts(
            listOf(
                meta("a", execution = "running"),
                meta("b", execution = "waiting_for_confirmation"),
                meta("c", execution = "finished"),
                meta("d", sandbox = "PAUSED"),
                meta("e", execution = "error"),
                meta("f"),
            ),
        )
        assertEquals(1, counts.working)
        assertEquals(1, counts.needsYou)
        assertEquals(1, counts.done)
        assertEquals(1, counts.paused)
        assertEquals(1, counts.error)
        assertEquals(5, counts.total)
    }
}
