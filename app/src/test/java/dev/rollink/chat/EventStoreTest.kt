package dev.rollink.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.data.EventStore
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.SendState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EventStoreTest {

    private fun store(): EventStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        return EventStore(context, "order-test")
    }

    @Test
    fun `load returns messages in time order even when they arrive backwards`() = runBlocking {
        val store = store()
        // Simulates a history page arriving newest-first before older pages.
        store.upsert(ChatMessage("c", "ketiga", false, 3_000))
        store.upsert(ChatMessage("a", "pertama", false, 1_000))
        store.upsert(ChatMessage("b", "kedua", false, 2_000))

        assertEquals(listOf("pertama", "kedua", "ketiga"), store.load().map { it.text })
    }

    @Test
    fun `a store written without its header is discarded`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        val file = context.filesDir.resolve("chat").apply { mkdirs() }.resolve("leaky.jsonl")
        // Rows another conversation wrote during a switch: no header, so untrustworthy.
        file.writeText("""{"id":"x","text":"bocor","mine":false,"timestampMs":1}""" + "\n")

        val store = EventStore(context, "leaky")

        assertEquals(emptyList<String>(), store.load().map { it.text })
        assertEquals(false, file.exists())
    }

    @Test
    fun `a store reopens with its own rows`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        EventStore(context, "reopen").upsert(ChatMessage("m1", "tersimpan", false, 5_000))

        val reopened = EventStore(context, "reopen")

        assertEquals(listOf("tersimpan"), reopened.load().map { it.text })
    }

    @Test
    fun `equal timestamps keep their arrival order`() = runBlocking {
        val store = store()
        store.upsert(ChatMessage("x", "satu", false, 1_000))
        store.upsert(ChatMessage("y", "dua", false, 1_000))

        assertEquals(listOf("satu", "dua"), store.load().map { it.text })
    }

    @Test
    fun `a delivered bubble and its server copy load as one message`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        val store = EventStore(context, "c-1")
        store.upsert(
            ChatMessage(
                id = "local-1",
                text = "halo",
                mine = true,
                timestampMs = 1_700_000_500_000L,
                state = SendState.SENT,
            ),
        )
        store.upsert(
            ChatMessage(
                id = "evt-1",
                text = "halo",
                mine = true,
                timestampMs = 1_700_000_502_000L,
            ),
        )

        val loaded = EventStore(context, "c-1").load()

        assertEquals(listOf("evt-1"), loaded.map { it.id })
        // The duplicate is gone from disk too, so it cannot come back on the next open.
        assertEquals(listOf("evt-1"), EventStore(context, "c-1").load().map { it.id })
    }

    @Test
    fun `count ignores an echoed optimistic copy`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        val store = EventStore(context, "c-count")
        store.upsert(
            ChatMessage(
                id = "local-1",
                text = "halo",
                mine = true,
                timestampMs = 1_700_000_500_000L,
                state = SendState.SENT,
            ),
        )
        store.upsert(
            ChatMessage(
                id = "evt-1",
                text = "halo",
                mine = true,
                timestampMs = 1_700_000_502_000L,
            ),
        )

        assertEquals(
            "count must match what load() can show, or 'more history' never clears",
            1,
            store.count(),
        )
    }

    @Test
    fun `compaction keeps the newest messages, not the last ones written`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.resolve("chat").deleteRecursively()
        val store = EventStore(context, "c-compact")
        // A history backfill arrives newest page first, so arrival order is descending.
        // Exactly one row past the limit, so compaction runs on the last insert and nothing
        // older arrives afterwards to mask which half survived.
        val total = 4_100
        val oldestInserted = 100
        for (index in total downTo oldestInserted) {
            store.upsert(
                ChatMessage(
                    id = "evt-$index",
                    text = "pesan $index",
                    mine = false,
                    timestampMs = 1_700_000_000_000L + index * 1_000L,
                ),
            )
        }

        val loaded = store.load(limit = 10_000)

        assertTrue("store shrank unexpectedly: ${loaded.size}", loaded.size == 2_000)
        assertTrue(
            "the newest message was dropped by compaction: ${loaded.lastOrNull()?.text}",
            loaded.lastOrNull()?.id == "evt-$total",
        )
        assertTrue(
            "compaction must drop the oldest rows: ${loaded.firstOrNull()?.id}",
            loaded.first().timestampMs > 1_700_000_000_000L + (total - 2_000) * 1_000L,
        )
    }
}
