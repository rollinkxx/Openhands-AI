package dev.rollink.chat.data

import java.io.IOException
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink

/**
 * Streams an attachment while reporting how many bytes have left the device. Cancellation is
 * checked between chunks so a user-initiated cancel stops the upload without buffering the
 * whole file again.
 */
internal class ProgressRequestBody(
    private val bytes: ByteArray,
    private val mediaType: MediaType?,
    private val onProgress: ((sent: Long, total: Long) -> Unit)? = null,
    private val isCancelled: () -> Boolean = { false },
) : RequestBody() {
    override fun contentType(): MediaType? = mediaType

    override fun contentLength(): Long = bytes.size.toLong()

    override fun writeTo(sink: BufferedSink) {
        val total = bytes.size.toLong()
        var sent = 0L
        while (sent < total) {
            if (isCancelled()) throw IOException(CANCELLED)
            val end = minOf(total, sent + CHUNK_BYTES)
            sink.write(bytes, sent.toInt(), (end - sent).toInt())
            sent = end
            onProgress?.invoke(sent, total)
        }
        if (total == 0L) onProgress?.invoke(0, 0)
    }

    companion object {
        const val CANCELLED = "unggahan dibatalkan"
        private const val CHUNK_BYTES = 8L * 1024L
    }
}
