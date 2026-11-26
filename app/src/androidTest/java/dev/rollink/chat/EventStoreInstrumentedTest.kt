package dev.rollink.chat

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rollink.chat.data.EventStore
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.SendState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real file system, real process lifetime: the store is the only copy of the transcript. */
@RunWith(AndroidJUnit4::class)
class EventStoreInstrumentedTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val conversationId = "instrumented-${System.nanoTime()}"

    private fun message(id: String, at: Long, text: String = "pesan $id") = ChatMessage(
        id = id,
        text = text,
        mine = false,
        timestampMs = at,
        state = SendState.SENT,
    )

    @Test
    fun rowsSurviveANewStoreInstanceInTimeOrder() = runBlocking {
        val store = EventStore(context, conversationId)
        // Backfill arrives newest first; the store must still hand back a chronological list.
        store.upsert(message("m3", 3_000))
        store.upsert(message("m1", 1_000))
        store.upsert(message("m2", 2_000))

        val reopened = EventStore(context, conversationId).load()

        assertEquals(listOf("m1", "m2", "m3"), reopened.map { it.id })
        assertEquals(3, EventStore(context, conversationId).count())
    }

    @Test
    fun theSameIdIsUpdatedInsteadOfDuplicated() = runBlocking {
        val store = EventStore(context, conversationId)
        store.upsert(message("m1", 1_000))
        store.upsert(message("m1", 1_000).copy(state = SendState.FAILED))

        val reloaded = EventStore(context, conversationId).load()

        assertEquals("a state change must not duplicate the row", 1, reloaded.size)
        assertEquals(SendState.FAILED, reloaded.single().state)
    }

    @Test
    fun removalIsPersisted() = runBlocking {
        val store = EventStore(context, conversationId)
        store.upsert(message("m1", 1_000))
        store.remove("m1")

        assertTrue(EventStore(context, conversationId).load().isEmpty())
    }

    @Test
    fun anotherConversationCannotReadTheseRows() = runBlocking {
        EventStore(context, conversationId).upsert(message("m1", 1_000))

        assertTrue(EventStore(context, "$conversationId-other").load().isEmpty())
    }
}
