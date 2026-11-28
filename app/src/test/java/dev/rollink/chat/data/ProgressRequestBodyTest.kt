package dev.rollink.chat.data

import java.io.IOException
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressRequestBodyTest {

    @Test
    fun `every chunk reports how much has been written`() {
        val bytes = ByteArray(20_000) { it.toByte() }
        val progress = mutableListOf<Pair<Long, Long>>()
        val body = ProgressRequestBody(bytes, null, onProgress = { sent, total -> progress += sent to total })
        val sink = Buffer()

        body.writeTo(sink)

        assertEquals(20_000L, sink.size)
        assertTrue("no progress was reported", progress.isNotEmpty())
        assertEquals(20_000L, progress.last().first)
        assertEquals(20_000L, progress.last().second)
        assertEquals("progress must be monotonic", progress.map { it.first }.sorted(), progress.map { it.first })
    }

    @Test
    fun `content length is the real byte count`() {
        val body = ProgressRequestBody(ByteArray(42), null)
        assertEquals(42L, body.contentLength())
    }

    @Test
    fun `a cancelled upload aborts with an IOException`() {
        val body = ProgressRequestBody(ByteArray(100_000), null, isCancelled = { true })

        assertThrows(IOException::class.java) { body.writeTo(Buffer()) }
    }

    @Test
    fun `an empty file still reports a final progress tick`() {
        val progress = mutableListOf<Pair<Long, Long>>()
        ProgressRequestBody(ByteArray(0), null, onProgress = { sent, total -> progress += sent to total })
            .writeTo(Buffer())

        assertEquals(listOf(0L to 0L), progress)
    }
}
