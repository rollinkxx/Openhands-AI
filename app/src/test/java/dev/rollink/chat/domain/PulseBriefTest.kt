package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PulseBriefTest {

    private fun meta(
        id: String,
        execution: String? = null,
        sandbox: String? = null,
        updatedAt: Long = 0,
        lastReplyAt: Long = 0,
        lastActivityAt: Long = 0,
    ) = ConversationMeta(
        id = id,
        title = id,
        executionStatus = execution,
        sandboxStatus = sandbox,
        updatedAt = updatedAt,
        lastReplyAt = lastReplyAt,
        lastActivityAt = lastActivityAt,
    )

    @Test
    fun `errors count as attention and sort after the oldest waiting`() {
        val waiting = meta("waiting", "waiting_for_confirmation", lastReplyAt = 1_000)
        val error = meta("error", "failed", updatedAt = 2_000)
        val working = meta("working", "running", updatedAt = 3_000)

        val brief = pulseBrief(listOf(working, error, waiting))

        assertEquals(listOf("waiting", "error"), brief.needsAttention.map { it.id })
        assertEquals("waiting", brief.oldestWaiting?.id)
        assertEquals(listOf("working"), brief.working.map { it.id })
        assertEquals(1, brief.counts.needsYou)
        assertEquals(1, brief.counts.error)
        assertEquals(1, brief.counts.working)
    }

    @Test
    fun `working conversations stay out of the attention list`() {
        val brief = pulseBrief(listOf(meta("working", "running", updatedAt = 3_000)))

        assertEquals(emptyList<ConversationMeta>(), brief.needsAttention)
        assertEquals(null, brief.oldestWaiting)
        assertEquals(1, brief.working.size)
    }

    @Test
    fun `unknown timestamps sort last`() {
        val unknown = meta("unknown", "waiting_for_confirmation")
        val known = meta("known", "waiting_for_confirmation", updatedAt = 5_000)

        val brief = pulseBrief(listOf(unknown, known))

        assertEquals("known", brief.oldestWaiting?.id)
        assertEquals(listOf("known", "unknown"), brief.needsAttention.map { it.id })
    }

    @Test
    fun `filter keeps only the requested pulse state`() {
        val waiting = meta("waiting", "waiting_for_confirmation", lastReplyAt = 1_000)
        val error = meta("error", "failed", updatedAt = 2_000)
        val working = meta("working", "running", updatedAt = 3_000)
        val all = listOf(working, error, waiting)

        assertEquals(all, filterByConversationFilter(all, ConversationFilter.ALL))
        assertEquals(
            listOf("waiting", "error"),
            filterByConversationFilter(all, ConversationFilter.NEEDS_ATTENTION).map { it.id },
        )
        assertEquals(
            listOf("working"),
            filterByConversationFilter(all, ConversationFilter.WORKING).map { it.id },
        )
    }

    @Test
    fun `brief counts every pulse state`() {
        val brief = pulseBrief(
            listOf(
                meta("working", "running"),
                meta("waiting", "awaiting_user"),
                meta("error", "failed"),
                meta("paused", sandbox = "paused"),
                meta("done", "finished"),
            ),
        )

        assertEquals(PulseCounts(working = 1, needsYou = 1, done = 1, paused = 1, error = 1), brief.counts)
    }
}
