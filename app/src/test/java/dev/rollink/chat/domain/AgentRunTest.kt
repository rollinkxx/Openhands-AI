package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRunTest {

    @Test
    fun `known tools get a human label`() {
        assertEquals("Menjalankan perintah", AgentRun.humanizeActivity("terminal", "bash -lc ls"))
        assertEquals("Mengubah berkas", AgentRun.humanizeActivity("file_editor", "edit"))
        assertEquals("Mengubah berkas", AgentRun.humanizeActivity("STR_REPLACE_EDITOR", "edit"))
    }

    @Test
    fun `an unknown tool keeps the server summary`() {
        assertEquals("Memanggil API", AgentRun.humanizeActivity("custom_tool", "Memanggil API"))
    }

    @Test
    fun `an empty label never produces an empty activity`() {
        assertEquals("Bekerja", AgentRun.humanizeActivity(null, "   "))
    }

    @Test
    fun `server statuses map to typed phases`() {
        assertEquals(AgentRunPhase.THINKING, AgentRun.phaseForStatus("running"))
        assertEquals(AgentRunPhase.DONE, AgentRun.phaseForStatus("finished"))
        assertEquals(AgentRunPhase.DONE, AgentRun.phaseForStatus("IDLE"))
        assertEquals(AgentRunPhase.FAILED, AgentRun.phaseForStatus("error"))
        assertEquals(AgentRunPhase.PAUSED, AgentRun.phaseForStatus("paused"))
        assertEquals(AgentRunPhase.WAITING, AgentRun.phaseForStatus("waiting"))
        assertEquals(AgentRunPhase.WAITING_USER, AgentRun.phaseForStatus("waiting_for_confirmation"))
        assertEquals(AgentRunPhase.WAITING_USER, AgentRun.phaseForStatus("awaiting_user"))
        assertNull(AgentRun.phaseForStatus("something-new"))
    }

    @Test
    fun `an active phase clears a stale terminal status`() {
        assertEquals("running", AgentRun.statusForPhase(AgentRunPhase.TOOL))
        assertEquals("running", AgentRun.statusForPhase(AgentRunPhase.THINKING))
        assertEquals("waiting", AgentRun.statusForPhase(AgentRunPhase.WAITING))
        assertEquals("waiting_for_confirmation", AgentRun.statusForPhase(AgentRunPhase.WAITING_USER))
        assertEquals("error", AgentRun.statusForPhase(AgentRunPhase.FAILED))
        assertEquals("finished", AgentRun.statusForPhase(AgentRunPhase.DONE))
    }

    @Test
    fun `a terminal phase is not active`() {
        assertFalse(AgentProgress(phase = AgentRunPhase.DONE).active)
        assertFalse(AgentProgress(phase = AgentRunPhase.FAILED).active)
        assertFalse(AgentProgress(phase = AgentRunPhase.PAUSED).active)
        assertTrue(AgentProgress(phase = AgentRunPhase.TOOL).active)
        assertTrue(AgentProgress(phase = AgentRunPhase.WAITING_USER).active)
    }

    @Test
    fun `upload progress reports a bounded percentage`() {
        assertEquals(50, UploadProgress("a.bin", 1, 1, 50, 100).percent)
        assertEquals(0, UploadProgress("a.bin", 1, 1, 0, 0).percent)
        assertEquals(100, UploadProgress("a.bin", 1, 1, 200, 100).percent)
    }
}
