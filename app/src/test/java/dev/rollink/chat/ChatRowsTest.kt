package dev.rollink.chat

import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.ui.ChatRow
import dev.rollink.chat.ui.buildRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `consecutive activities become one row and reasoning is hidden`() {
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

        val rows = buildRows(state)

        assertEquals(4, rows.size)
        assertEquals("u1", (rows[0] as ChatRow.Bubble).message.id)

        val firstRun = rows[1] as ChatRow.Activities
        assertEquals(listOf("a1", "a2"), firstRun.messages.map { it.id })

        assertEquals("r1", (rows[2] as ChatRow.Bubble).message.id)

        val lastRun = rows[3] as ChatRow.Activities
        assertEquals(listOf("a3"), lastRun.messages.map { it.id })

        val visible = rows.flatMap { row ->
            when (row) {
                is ChatRow.Bubble -> listOf(row.message)
                is ChatRow.Activities -> row.messages
            }
        }
        assertTrue(visible.none { it.kind == MessageKind.THINKING })
    }

    @Test
    fun `a transcript with only reasoning has no rows`() {
        val state = ChatUiState(
            messages = listOf(thinking("t1", "Masih berpikir.", 1)),
        )

        assertTrue(buildRows(state).isEmpty())
    }
}
