package dev.rollink.chat.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogxTest {

    @Before
    fun setUp() = Logx.clear()

    @After
    fun tearDown() = Logx.clear()

    @Test
    fun `fields are kept in order and the ring is bounded`() {
        Logx.i("Sync", "mulai", "percobaan" to 1, "status" to 200)
        repeat(500) { Logx.i("Sync", "langkah $it") }

        val snapshot = Logx.snapshot()
        assertTrue(snapshot.contains("I Sync: langkah 499"))
        assertFalse(snapshot.contains("percobaan=1"))
        assertEquals(200, snapshot.lines().size)
    }

    @Test
    fun `an error carries its type and redacted message`() {
        Logx.e("Api", "gagal", IllegalStateException("token pat_abcdefgh12345678"))

        val snapshot = Logx.snapshot()
        assertTrue(snapshot.contains("E Api: gagal"))
        assertTrue(snapshot.contains("IllegalStateException"))
        assertFalse(snapshot.contains("pat_abcdefgh12345678"))
    }

    @Test
    fun `an empty ring says so instead of returning nothing`() {
        assertEquals("belum ada catatan", Logx.snapshot())
    }
}
