package dev.rollink.chat.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/** Keeps image payloads small enough for a mobile upload without visible quality loss. */
object ImageCompressor {
    const val MAX_DIMENSION = 1600
    private const val JPEG_QUALITY = 85
    private const val DECODE_LIMIT = 3200
    private const val COMPRESS_THRESHOLD_BYTES = 1_500_000

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun compress(bytes: ByteArray, mimeType: String): Pair<ByteArray, String> {
        if (!mimeType.startsWith("image/")) return bytes to mimeType
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return bytes to mimeType
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        if (largest <= MAX_DIMENSION && bytes.size <= COMPRESS_THRESHOLD_BYTES) return bytes to mimeType

        var sample = 1
        while (largest / (sample * 2) >= DECODE_LIMIT) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return bytes to mimeType

        val scale = MAX_DIMENSION.toFloat() / maxOf(decoded.width, decoded.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        val output = ByteArrayOutputStream()
        val ok = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        val compressed = output.toByteArray()
        return if (ok && compressed.isNotEmpty() && compressed.size < bytes.size) {
            compressed to "image/jpeg"
        } else {
            bytes to mimeType
        }
    }
}
