package dev.rollink.chat.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AttachmentReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `reads a picked text file into memory`() {
        val file = File.createTempFile("catatan", ".txt").apply { writeText("halo agen") }
        try {
            val attachment = AttachmentReader.read(context, Uri.fromFile(file)).getOrThrow()
            assertEquals("halo agen", String(attachment.bytes))
            assertFalse(attachment.isImage)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `rejects a file larger than the memory cap`() {
        val file = File.createTempFile("besar", ".bin")
        try {
            file.outputStream().use { output ->
                val chunk = ByteArray(64 * 1024)
                repeat(AttachmentReader.MAX_BYTES / chunk.size + 1) { output.write(chunk) }
            }
            assertTrue(AttachmentReader.read(context, Uri.fromFile(file)).isFailure)
        } finally {
            file.delete()
        }
    }
}
