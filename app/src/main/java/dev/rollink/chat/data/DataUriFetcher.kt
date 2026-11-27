package dev.rollink.chat.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.Dimension
import java.net.URLDecoder
import java.util.Base64

/**
 * Coil 2 has no fetcher for `data:` URIs, but the agent server sends screenshots that way.
 * Without this every inline image falls through to the error state.
 */
private const val MAX_PIXELS = 16_000_000L

class DataUriFetcher(private val data: String, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val decoded = DataUri.decode(data) ?: error("Data URI gambar tidak valid")
        val bitmap = decodeBitmap(decoded.bytes) ?: error("Data URI gambar tidak dapat didekode")
        return DrawableResult(
            BitmapDrawable(options.context.resources, bitmap),
            false,
            DataSource.MEMORY,
        )
    }

    private fun decodeBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        if (bounds.outWidth.toLong() * bounds.outHeight > MAX_PIXELS) return null
        val targetWidth = (options.size.width as? Dimension.Pixels)?.px?.takeIf { it > 0 }
        val targetHeight = (options.size.height as? Dimension.Pixels)?.px?.takeIf { it > 0 }
        var sample = 1
        if (targetWidth != null && targetHeight != null) {
            while (bounds.outWidth / (sample * 2) >= targetWidth &&
                bounds.outHeight / (sample * 2) >= targetHeight
            ) {
                sample *= 2
            }
        }
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    /**
     * Coil maps every [String] to [Uri] before it looks for a fetcher, so a
     * `Fetcher.Factory<String>` is never selected for an image URL. Registering the factory
     * for [Uri] puts it in the same lookup step as Coil's HTTP fetcher.
     */
    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme.equals("data", ignoreCase = true) &&
                data.toString().startsWith("data:image/", ignoreCase = true)
            ) {
                DataUriFetcher(data.toString(), options)
            } else {
                null
            }
    }
}

internal object DataUri {
    data class Decoded(val mimeType: String, val bytes: ByteArray)

    private const val DATA_PREFIX = "data:"
    internal const val MAX_ENCODED_CHARS = 8 * 1024 * 1024

    fun decode(uri: String): Decoded? {
        if (!uri.startsWith(DATA_PREFIX)) return null
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val meta = uri.substring(DATA_PREFIX.length, comma)
        val payload = uri.substring(comma + 1)
        val mimeType = meta.substringBefore(';').ifBlank { "image/*" }
        if (payload.length > MAX_ENCODED_CHARS || !mimeType.startsWith("image/")) return null
        val bytes = if (meta.contains(";base64", ignoreCase = true)) {
            val compact = payload.filterNot { it.isWhitespace() }
            runCatching { Base64.getDecoder().decode(compact) }
                .recoverCatching { Base64.getUrlDecoder().decode(compact) }
                .getOrNull()
        } else {
            URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
        }
        return bytes?.let { Decoded(mimeType, it) }
    }
}
