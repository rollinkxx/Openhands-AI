package dev.rollink.chat.util

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashReporterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var reporter: CrashReporter

    @Before
    fun setUp() {
        dir = folder.newFolder("crashes")
        reporter = CrashReporter(dir) { "versi=9.9.9 (99) sdk=34" }
        Logx.clear()
    }

    @After
    fun tearDown() {
        Logx.clear()
    }

    @Test
    fun `a crash is written with version, thread and the last log lines`() {
        Logx.i("Sync", "mulai", "percobaan" to 2)
        val worker = Thread({ }, "uji")
        val file = reporter.record(worker, IllegalStateException("rusak"))

        assertTrue(file != null && file.exists())
        val text = file!!.readText()
        assertTrue(text.contains("versi=9.9.9 (99) sdk=34"))
        assertTrue(text.contains("thread=uji"))
        assertTrue(text.contains("java.lang.IllegalStateException"))
        assertTrue(text.contains("I Sync: mulai"))
    }

    @Test
    fun `secrets never reach the report`() {
        Logx.e("Api", "ditolak", null, "auth" to "Bearer pat_abcdefgh12345678")
        val file = reporter.record(Thread.currentThread(), RuntimeException("boom"))!!

        val text = file.readText()
        assertFalse(text.contains("pat_abcdefgh12345678"))
        assertTrue(text.contains("[redacted]"))
    }

    @Test
    fun `only the newest reports are kept`() {
        repeat(8) { index ->
            val file = File(dir, "crash-20260101-00000$index-000.txt")
            file.writeText("laporan $index")
        }
        reporter.record(Thread.currentThread(), IllegalStateException("terbaru"))

        val kept = reporter.pending()
        assertEquals(5, kept.size)
        assertTrue(kept.first().name > "crash-20260101")
        assertTrue(reporter.latest()!!.contains("java.lang.IllegalStateException"))
    }

    @Test
    fun `pending reports are newest first and clearing removes them`() {
        File(dir, "crash-20260101-000001-000.txt").writeText("lama")
        File(dir, "crash-20260102-000001-000.txt").writeText("baru")
        assertEquals(
            listOf("crash-20260102-000001-000.txt", "crash-20260101-000001-000.txt"),
            reporter.pending().map { it.name },
        )

        reporter.clear()
        assertTrue(reporter.pending().isEmpty())
        assertEquals(null, reporter.latest())
    }

    @Test
    fun `an unwritable directory returns null instead of throwing`() {
        val blocked = File(dir, "file-not-dir").apply { writeText("x") }
        val broken = CrashReporter(blocked) { "versi=1" }
        assertEquals(null, broken.record(Thread.currentThread(), RuntimeException("x")))
    }

    @Test
    fun `the reports directory lives under the app files`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(File(context.filesDir, "crashes"), CrashReporter.reportsDir(context))
    }
}
