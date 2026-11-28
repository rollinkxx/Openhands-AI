package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusTextTest {

    private fun label(streaming: Boolean = false, execution: String? = null, sandbox: String? = "RUNNING") =
        statusLabel(streaming, execution, sandbox, "agen otonom")

    @Test
    fun `a dead socket with working REST is reported as no realtime`() {
        // REST still works, so "offline" would be too strong; "terhubung" would hide that
        // realtime delivery is gone.
        assertEquals(
            "tanpa realtime",
            statusLine(
                streamingActive = false,
                executionStatus = "idle",
                sandboxStatus = "RUNNING",
                fallback = "agen menunggu",
                connection = Connection.OFFLINE,
                restHealthy = true,
            ),
        )
    }

    @Test
    fun `offline is shown once the REST API itself fails`() {
        assertEquals(
            "offline",
            statusLine(
                streamingActive = false,
                executionStatus = "running",
                sandboxStatus = "RUNNING",
                fallback = "agen otonom",
                connection = Connection.OFFLINE,
                restHealthy = false,
            ),
        )
    }

    @Test
    fun `a running agent beats a stale finished status`() {
        assertEquals("berpikir…", label(execution = "running"))
    }

    @Test
    fun `streaming wins over everything`() {
        assertEquals("sedang menulis…", label(streaming = true, execution = "running"))
    }

    @Test
    fun `paused sandbox is reported before idle`() {
        assertEquals("sandbox dijeda", label(execution = "idle", sandbox = "PAUSED"))
    }

    @Test
    fun `every execution status the server reports is translated`() {
        assertEquals("menunggu agen", label(execution = "queued"))
        assertEquals("menunggu agen", label(execution = "waiting"))
        assertEquals("menunggu konfirmasi", label(execution = "waiting_for_confirmation"))
        assertEquals("menunggu konfirmasi", label(execution = "awaiting_user"))
        assertEquals("dijeda", label(execution = "paused"))
        assertEquals("macet", label(execution = "stuck"))
        assertEquals("ada masalah", label(execution = "error"))
        assertEquals("menghapus…", label(execution = "deleting"))
    }

    @Test
    fun `loading history is announced`() {
        assertEquals(
            "memuat riwayat…",
            statusLine(false, "idle", "RUNNING", "agen otonom", Connection.LIVE, loadingHistory = true),
        )
    }

    @Test
    fun `finished reads as connected`() {
        assertEquals("terhubung", label(execution = "finished"))
    }

    @Test
    fun `idle sandbox that is running reads as ready`() {
        assertEquals("terhubung", label(execution = "idle"))
    }

    @Test
    fun `a live connection keeps the agent status`() {
        assertEquals("terhubung", statusLine(false, "idle", "RUNNING", "agen otonom", Connection.LIVE))
    }

    @Test
    fun `polling keeps the agent status while the dot names the transport`() {
        assertEquals("terhubung", statusLine(false, "idle", "RUNNING", "agen otonom", Connection.POLLING))
        assertEquals("berpikir…", statusLine(false, "running", "RUNNING", "agen otonom", Connection.POLLING))
    }

    @Test
    fun `an offline connection replaces the status instead of appending to it`() {
        assertEquals(
            "offline",
            statusLine(
                false,
                "running",
                "RUNNING",
                "agen otonom",
                Connection.OFFLINE,
                restHealthy = false,
            ),
        )
        assertEquals(
            "offline",
            statusLine(
                false,
                "idle",
                "RUNNING",
                "agen otonom",
                Connection.OFFLINE,
                restHealthy = false,
            ),
        )
        assertEquals(
            "menyambung…",
            statusLine(false, "idle", "RUNNING", "agen otonom", Connection.CONNECTING),
        )
    }

    @Test
    fun `unknown state falls back to the supplied text`() {
        assertEquals("agen otonom", label(sandbox = null))
    }

    @Test
    fun `a failed REST call is offline even while the poll loop is running`() {
        // The poll loop labels the transport "polling" before its request fails; showing
        // "terhubung" then would claim a connection that does not exist.
        val line = statusLine(
            streamingActive = false,
            executionStatus = "finished",
            sandboxStatus = "RUNNING",
            fallback = "agen otonom",
            connection = Connection.POLLING,
            restHealthy = false,
        )
        assertEquals("offline", line)
    }

    @Test
    fun `a live socket keeps the agent status even after a failed REST call`() {
        val line = statusLine(
            streamingActive = false,
            executionStatus = "running",
            sandboxStatus = "RUNNING",
            fallback = "agen otonom",
            connection = Connection.LIVE,
            restHealthy = false,
        )
        assertEquals("berpikir…", line)
    }
}
