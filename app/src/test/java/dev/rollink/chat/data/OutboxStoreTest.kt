package dev.rollink.chat.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OutboxStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "outbox").deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.filesDir, "outbox").deleteRecursively()
    }

    private fun entry(
        clientId: String,
        conversationId: String = "c-1",
        text: String = "halo",
        createdAt: Long = 1_000L,
    ) = OutboxEntry(
        clientId = clientId,
        conversationId = conversationId,
        text = text,
        createdAt = createdAt,
    )

    @Test
    fun `entries survive a new store instance`() = runBlocking {
        OutboxStore(context, "profile-a").upsert(entry("k1"))

        val reopened = OutboxStore(context, "profile-a").load()

        assertEquals(1, reopened.size)
        assertEquals("k1", reopened.first().clientId)
        assertEquals("halo", reopened.first().text)
    }

    @Test
    fun `each account has its own outbox`() = runBlocking {
        OutboxStore(context, "profile-a").upsert(entry("a1"))
        val other = OutboxStore(context, "profile-b")

        assertTrue("another account must not see this outbox", other.load().isEmpty())
    }

    @Test
    fun `remove and clear delete the durable rows`() = runBlocking {
        val store = OutboxStore(context, "profile-a")
        store.upsert(entry("k1"))
        store.upsert(entry("k2"))

        store.remove("k1")
        assertEquals(listOf("k2"), store.load().map { it.clientId })

        store.clear()
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `reassign moves pending sends to the adopted conversation id`() = runBlocking {
        val store = OutboxStore(context, "profile-a")
        store.upsert(entry("k1", conversationId = "local-id"))

        store.reassign("local-id", "server-id")

        assertEquals("server-id", store.load().single().conversationId)
    }

    @Test
    fun `a file from another profile is discarded, never merged`() = runBlocking {
        val dir = File(context.filesDir, "outbox").apply { mkdirs() }
        File(dir, "profile-a.jsonl").writeText(
            """{"v":1,"profileKey":"someone-else"}""" + "\n" +
                """{"clientId":"x","conversationId":"c-1","text":"rahasia","createdAt":1}""" + "\n",
        )

        val loaded = OutboxStore(context, "profile-a").load()

        assertTrue("a mismatched header must not be trusted: $loaded", loaded.isEmpty())
    }
}
