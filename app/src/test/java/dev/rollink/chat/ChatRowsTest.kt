package dev.rollink.chat

import dev.rollink.chat.domain.AgentTask
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.ui.ChatEntry
import dev.rollink.chat.ui.ChatRow
import dev.rollink.chat.ui.buildRows
import dev.rollink.chat.ui.entryContentType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatRowsTest {

    private fun text(id: String, body: String, mine: Boolean, ts: Long): ChatMessage {
        return ChatMessage(id, body, mine, ts)
    }

    private fun activity(id: String, body: String, ts: Long): ChatMessage {
        return ChatMessage(id, body, mine = false, timestampMs = ts, kind = MessageKind.ACTIVITY)
    }

    private fun thinking(id: String, body: String, ts: Long): ChatMessage {
        return ChatMessage(id, body, mine = false, timestampMs = ts, kind = MessageKind.THINKING)
    }

    @Test
    fun `consecutive activities become one row and reasoning stays visible`() {
        val state = ChatUiState(
            messages = listOf(
                text("u1", "kerjakan", mine = true, ts = 1),
                thinking("t1", "Saya perlu membaca berkas.", 2),
                activity("a1", "membaca berkas", 3),
                activity("a2", "menjalankan tes", 4),
                thinking("t2", "Tes selesai, sekarang menulis laporan.", 5),
                text("r1", "Selesai.", mine = false, ts = 6),
                activity("a3", "menulis laporan", 7),
            ),
        )

        val rows = buildRows(state.messages)

        assertEquals(6, rows.size)
        assertEquals("u1", (rows[0] as ChatRow.Bubble).message.id)

        val firstThinking = rows[1] as ChatRow.Thinking
        assertEquals(listOf("t1"), firstThinking.messages.map { it.id })

        val firstRun = rows[2] as ChatRow.Activities
        assertEquals(listOf("a1", "a2"), firstRun.messages.map { it.id })

        val secondThinking = rows[3] as ChatRow.Thinking
        assertEquals(listOf("t2"), secondThinking.messages.map { it.id })

        assertEquals("r1", (rows[4] as ChatRow.Bubble).message.id)

        val lastRun = rows[5] as ChatRow.Activities
        assertEquals(listOf("a3"), lastRun.messages.map { it.id })

        val visible = rows.flatMap { row ->
            when (row) {
                is ChatRow.Bubble -> listOf(row.message)
                is ChatRow.Activities -> row.messages
                is ChatRow.Thinking -> row.messages
                is ChatRow.Tasks -> listOf(row.message)
            }
        }
        assertEquals(2, visible.count { it.kind == MessageKind.THINKING })
    }

    @Test
    fun `only the newest task list is rendered`() {
        val first = ChatMessage(
            "tasks-1",
            "",
            mine = false,
            timestampMs = 1,
            kind = MessageKind.TASKS,
            tasks = listOf(AgentTask("Lama")),
        )
        val latest = ChatMessage(
            "tasks-2",
            "",
            mine = false,
            timestampMs = 2,
            kind = MessageKind.TASKS,
            tasks = listOf(AgentTask("Baru")),
        )
        val rows = buildRows(listOf(first, latest))

        assertEquals(1, rows.size)
        assertEquals("tasks-2", (rows[0] as ChatRow.Tasks).message.id)
    }

    @Test
    fun `a transcript with only reasoning still shows a thinking row`() {
        val state = ChatUiState(
            messages = listOf(thinking("t1", "Masih berpikir.", 1)),
        )

        val rows = buildRows(state.messages)
        assertEquals(1, rows.size)
        assertEquals("t1", (rows[0] as ChatRow.Thinking).messages.single().id)
    }

    /**
     * The screen keys its `remember` on the message list, so a streaming token must not be able
     * to change the rows. This pins the invariant that made the transcript rebuild per token.
     */
    @Test
    fun `row building ignores streaming and composer state`() {
        val messages = listOf(
            text("u1", "kerjakan", mine = true, ts = 1),
            thinking("t1", "Saya membaca berkas.", 2),
            activity("a1", "membaca berkas", 3),
            text("r1", "Selesai.", mine = false, ts = 4),
        )
        val idle = ChatUiState(messages = messages)
        val streaming = idle.copy(
            streamingText = "jawaban sedang mengalir",
            streamingActive = true,
            sending = true,
            draft = "draf baru",
        )

        assertEquals(buildRows(idle.messages), buildRows(streaming.messages))
        assertEquals(buildRows(messages), buildRows(messages))
    }

    /** Every row shape needs its own lazy-list content type, or recycled slots blink. */
    @Test
    fun `each row shape maps to a distinct content type`() {
        val rows = buildRows(
            listOf(
                text("u1", "kerjakan", mine = true, ts = 1),
                thinking("t1", "Saya membaca berkas.", 2),
                activity("a1", "membaca berkas", 3),
                ChatMessage(
                    "tasks-1",
                    "",
                    mine = false,
                    timestampMs = 4,
                    kind = MessageKind.TASKS,
                    tasks = listOf(AgentTask("Lama")),
                ),
                text("r1", "Selesai.", mine = false, ts = 5),
            ),
        )
        val types = rows.map { entryContentType(ChatEntry.Row(it)) }
        assertEquals(
            listOf("bubble", "thinking", "activity", "tasks", "bubble"),
            types,
        )
        val day = ChatEntry.Day(LocalDate.MIN, "1 Januari 2026")
        assertEquals("day", entryContentType(day))
    }
}
