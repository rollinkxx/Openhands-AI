package dev.rollink.chat

import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.util.CacheInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheInfoTest {

    private val context = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `clear removes cache files but keeps files outside the cache`() {
        val cached = File(context.cacheDir, "images").apply { mkdirs() }
        File(cached, "one.bin").writeBytes(ByteArray(2048))
        val kept = File(context.filesDir, "transcript.json").apply { writeText("keep") }

        assertTrue(CacheInfo.sizeBytes(context) >= 2048)
        CacheInfo.clear(context)

        assertTrue(!cached.exists())
        assertEquals("keep", kept.readText())
    }

    @Test
    fun `format uses readable units`() {
        assertEquals("512 B", CacheInfo.format(512))
        assertEquals("2 KB", CacheInfo.format(2048))
        assertEquals("1.5 MB", CacheInfo.format(1024 * 1024 + 512 * 1024))
    }
}
