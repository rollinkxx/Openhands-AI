package dev.rollink.chat.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes redacted crash reports into a private directory and keeps the newest few. Nothing is
 * uploaded: a report only leaves the device when the user copies or shares it from Settings.
 */
class CrashReporter(
    private val dir: File,
    private val maxReports: Int = 5,
    private val header: () -> String,
) {

    /** Returns the handler that was installed before, so a test can put it back. */
    fun install(): Thread.UncaughtExceptionHandler? {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(thread, error) }
            previous?.uncaughtException(thread, error)
        }
        return previous
    }

    fun record(thread: Thread, error: Throwable): File? = runCatching {
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val file = File(dir, "crash-$stamp.txt")
        val text = buildString {
            appendLine(header())
            appendLine("waktu=${SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())}")
            appendLine("thread=${thread.name}")
            appendLine("error=${error.javaClass.name}")
            appendLine()
            appendLine(error.stackTraceToString())
            appendLine("--- catatan terakhir ---")
            append(Logx.snapshot())
        }
        file.writeText(Redact.text(text))
        trim()
        file
    }.getOrNull()

    fun pending(): List<File> =
        (dir.listFiles { file -> file.isFile && file.name.startsWith("crash-") } ?: emptyArray())
            .sortedByDescending { it.name }

    fun latest(): String? = pending().firstOrNull()?.let { runCatching { it.readText() }.getOrNull() }

    fun clear() {
        pending().forEach { runCatching { it.delete() } }
    }

    private fun trim() {
        pending().drop(maxReports).forEach { runCatching { it.delete() } }
    }

    companion object {
        fun reportsDir(context: Context): File = File(context.filesDir, "crashes")
    }
}
