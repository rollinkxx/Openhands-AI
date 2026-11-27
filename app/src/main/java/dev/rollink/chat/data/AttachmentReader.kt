package dev.rollink.chat.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.rollink.chat.domain.OutgoingAttachment
import java.io.ByteArrayOutputStream

/** Reads a picked document into memory. The size cap keeps one pick from exhausting the heap. */
object AttachmentReader {
    const val MAX_BYTES = 3 * 1024 * 1024
    private const val BUFFER_SIZE = 8 * 1024

    fun read(context: Context, uri: Uri): Result<OutgoingAttachment> = runCatching {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val name = queryName(context, uri) ?: "lampiran"
        val declaredSize = querySize(context, uri)
        if (declaredSize != null && declaredSize > MAX_BYTES) {
            error("Lampiran melebihi 3 MB.")
        }
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_BYTES) error("Lampiran melebihi 3 MB.")
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: error("Lampiran tidak dapat dibuka.")
        val (storedBytes, storedMime) = if (mimeType.startsWith("image/")) {
            ImageCompressor.compress(bytes, mimeType)
        } else {
            bytes to mimeType
        }
        OutgoingAttachment(
            name = name,
            mimeType = storedMime,
            bytes = storedBytes,
            isImage = storedMime.startsWith("image/"),
        )
    }

    private fun queryName(context: Context, uri: Uri): String? = query(context, uri) { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }

    private fun querySize(context: Context, uri: Uri): Long? = query(context, uri) { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
            cursor.getLong(index)
        } else {
            null
        }
    }

    private fun <T> query(context: Context, uri: Uri, block: (android.database.Cursor) -> T): T? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use(block)
    }.getOrNull()
}
