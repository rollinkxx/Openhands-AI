package dev.rollink.chat.util

import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import okhttp3.Dispatcher

/**
 * OkHttp notifies its callback and then rethrows runtime failures on the dispatcher thread.
 * A malformed URL from an untrusted event must become a failed request, not a process crash.
 */
object HttpDispatchers {

    private const val KEEP_ALIVE_SECONDS = 60L

    fun logging(threadName: String): Dispatcher {
        val executor = ThreadPoolExecutor(
            0,
            Int.MAX_VALUE,
            KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            SynchronousQueue(),
        ) { runnable ->
            Thread(runnable, threadName).apply {
                isDaemon = true
                setUncaughtExceptionHandler { _, error ->
                    Logx.e("Http", "async failure", error, "thread" to threadName)
                }
            }
        }
        return Dispatcher(executor)
    }
}
