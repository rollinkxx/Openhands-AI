package dev.rollink.chat

import androidx.work.ListenableWorker
import dev.rollink.chat.service.syncResult
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncWorkerTest {

    @Test
    fun `a successful catch-up finishes the work`() = runBlocking {
        val result = syncResult { }

        assertEquals(ListenableWorker.Result.success(), result)
    }

    @Test
    fun `a transient failure asks WorkManager to retry`() = runBlocking {
        val result = syncResult { throw IOException("jaringan putus") }

        assertEquals(ListenableWorker.Result.retry(), result)
    }
}
