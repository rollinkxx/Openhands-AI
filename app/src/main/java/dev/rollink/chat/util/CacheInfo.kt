package dev.rollink.chat.util

import android.content.Context
import java.io.File

/** Reports and clears only disposable caches; transcripts and the encrypted profile stay. */
object CacheInfo {
    fun sizeBytes(context: Context): Long = context.cacheDir.directorySize()

    fun clear(context: Context): Long {
        val before = sizeBytes(context)
        context.cacheDir.listFiles().orEmpty().forEach { it.deleteRecursively() }
        return before
    }

    fun format(bytes: Long): String = when {
        bytes >= BYTES_PER_MB -> "%.1f MB".format(bytes / BYTES_PER_MB.toDouble())
        bytes >= BYTES_PER_KB -> "%.0f KB".format(bytes / BYTES_PER_KB.toDouble())
        else -> "$bytes B"
    }

    private fun File.directorySize(): Long = walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private const val BYTES_PER_KB = 1024L
    private const val BYTES_PER_MB = BYTES_PER_KB * 1024L
}
