package dev.rollink.chat.util

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpDispatchersTest {

    @Test
    fun `an uncaught async failure is logged instead of killing the thread`() {
        val started = CountDownLatch(1)
        val dispatcher = HttpDispatchers.logging("test-http")
        dispatcher.executorService.execute {
            started.countDown()
            error("boom")
        }

        assertTrue(started.await(2, TimeUnit.SECONDS))
        try {
            val logged = (1..40).any {
                if (Logx.snapshot().contains("thread=test-http")) return@any true
                Thread.sleep(25)
                false
            }
            assertTrue("async failure was not logged", logged)
        } finally {
            dispatcher.executorService.shutdownNow()
        }
    }
}
