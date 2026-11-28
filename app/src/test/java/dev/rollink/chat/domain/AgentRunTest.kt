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
        assertEquals(AgentRunPhase.WAITING, AgentRun.phaseForStatus("paused"))
        assertNull(AgentRun.phaseForStatus("something-new"))
    }

    @Test
    fun `a terminal phase is not active`() {
        assertFalse(AgentProgress(phase = AgentRunPhase.DONE).active)
        assertFalse(AgentProgress(phase = AgentRunPhase.FAILED).active)
        assertTrue(AgentProgress(phase = AgentRunPhase.TOOL).active)
    }

    @Test
    fun `upload progress reports a bounded percentage`() {
        assertEquals(50, UploadProgress("a.bin", 1, 1, 50, 100).percent)
        assertEquals(0, UploadProgress("a.bin", 1, 1, 0, 0).percent)
        assertEquals(100, UploadProgress("a.bin", 1, 1, 200, 100).percent)
    }
}
