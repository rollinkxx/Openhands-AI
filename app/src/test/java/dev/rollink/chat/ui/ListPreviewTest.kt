package dev.rollink.chat.ui

import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ConversationMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #33 and #19 are pure decisions: which line a row shows, and where the "new messages" divider
 * belongs. Both are checked without Compose so the rules stay readable.
 */
class ListPreviewTest {

    private fun meta(preview: String = "", updatedAt: Long = 0, lastActivity: String = "", lastActivityAt: Long = 0) =
        ConversationMeta(
            id = "c-1",
            title = "Percakapan",
            preview = preview,
            updatedAt = updatedAt,
            lastActivity = lastActivity,
            lastActivityAt = lastActivityAt,
        )

    private fun text(id: String, mine: Boolean, ts: Long) =
        ChatMessage(id = id, text = "pesan $id", mine = mine, timestampMs = ts)

    @Test
    fun `tool names become plain words`() {
        assertEquals(ActivityKind.COMMAND, activityKind("terminal"))
        assertEquals(ActivityKind.COMMAND, activityKind("execute_bash"))
        assertEquals(ActivityKind.EDITING, activityKind("str_replace_editor"))
        assertEquals(ActivityKind.READING, activityKind("read_file"))
        assertEquals(ActivityKind.PLANNING, activityKind("task_tracker"))
        assertEquals(ActivityKind.SEARCHING, activityKind("grep"))
        assertEquals(ActivityKind.FINISHING, activityKind("finish"))
        assertEquals(ActivityKind.GENERIC, activityKind("aksi"))
    }

    @Test
    fun `every named status has a string and the generic one keeps the raw label`() {
        listOf(
            ActivityKind.COMMAND,
            ActivityKind.PLANNING,
            ActivityKind.EDITING,
            ActivityKind.READING,
            ActivityKind.SEARCHING,
            ActivityKind.FINISHING,
        ).forEach { kind ->
            assertTrue("$kind needs a label", activityLabelRes(kind) != null)
        }
        assertNull("generic labels come from the server", activityLabelRes(ActivityKind.GENERIC))
    }

    @Test
    fun `a final message wins over an older activity`() {
        val state = listPreview(
            meta(preview = "sudah selesai", updatedAt = 2_000, lastActivity = "terminal", lastActivityAt = 1_000),
            3_000,
        )
        assertEquals(ListPreview.Final("sudah selesai"), state)
    }

    @Test
    fun `a live activity becomes a humanised status with elapsed time`() {
        val state = listPreview(
            meta(preview = "lama", updatedAt = 1_000, lastActivity = "terminal", lastActivityAt = 61_000),
            181_000,
        )
        assertTrue("expected an active preview, was $state", state is ListPreview.Active)
        val active = state as ListPreview.Active
        assertEquals(ActivityKind.COMMAND, active.kind)
        assertEquals(Elapsed.Minutes(2), active.elapsed)
        assertTrue("two minutes is not stale", !active.stale)
    }

    @Test
    fun `an activity older than two minutes is reported as still working`() {
        val state = listPreview(
            meta(preview = "lama", updatedAt = 1_000, lastActivity = "read_file", lastActivityAt = 1_000),
            1_000 + ACTIVE_STALE_MS + 1,
        ) as ListPreview.Active
        assertTrue("3+ minutes without a tool call is stale", state.stale)
    }

    @Test
    fun `an active agent without a tool label waits for the reply`() {
        val state = listPreview(meta(preview = "halo", updatedAt = 5, lastActivityAt = 5), 10)
        assertEquals(ListPreview.Waiting, state)
    }

    @Test
    fun `elapsed time is coarse`() {
        assertEquals(Elapsed.JustNow, elapsedSince(0))
        assertEquals(Elapsed.JustNow, elapsedSince(59_000))
        assertEquals(Elapsed.Minutes(1), elapsedSince(60_000))
        assertEquals(Elapsed.Minutes(59), elapsedSince(59 * 60_000L))
        assertEquals(Elapsed.Hours(2), elapsedSince(2 * 60 * 60_000L))
    }

    @Test
    fun `the unread divider sits before the first incoming message after the anchor`() {
        val entries = chatEntries(
            buildRows(
                listOf(
                    text("m1", mine = true, ts = 1_000),
                    text("m2", mine = false, ts = 2_000),
                    text("m3", mine = false, ts = 3_000),
                ),
            ),
            today = dayOf(3_000),
        )

        val index = unreadDividerIndex(entries, anchorTs = 2_000, following = false)

        // entries: 0 day chip, 1 m1, 2 m2, 3 m3
        assertEquals(3, index)
        val row = (entries[index] as ChatEntry.Row).row
        assertEquals("m3", row.chatMessage().id)
    }

    @Test
    fun `no divider while following or before anything is read`() {
        val entries = chatEntries(buildRows(listOf(text("m1", mine = false, ts = 1_000))), today = dayOf(1_000))
        assertEquals(-1, unreadDividerIndex(entries, anchorTs = 0, following = false))
        assertEquals(-1, unreadDividerIndex(entries, anchorTs = 500, following = true))
    }

    @Test
    fun `your own messages are never marked new`() {
        val entries = chatEntries(
            buildRows(
                listOf(
                    text("m1", mine = false, ts = 1_000),
                    text("m2", mine = true, ts = 2_000),
                ),
            ),
            today = dayOf(2_000),
        )
        assertEquals(-1, unreadDividerIndex(entries, anchorTs = 1_000, following = false))
    }
}
