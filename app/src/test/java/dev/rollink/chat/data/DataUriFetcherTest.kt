package dev.rollink.chat.data

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import coil.fetch.DrawableResult
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.Options
import coil.request.SuccessResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DataUriFetcherTest {
    @Test
    fun `the fetcher decodes a base64 image data uri`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val png = "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFElEQVR4nGP8z8Dwn4GBgYGJ" +
            "AQoAHxcCAk+Uzr4AAAAASUVORK5CYII="
        val result = DataUriFetcher("data:image/png;base64,$png", Options(context)).fetch()
        assertTrue("data URI must decode to a drawable: $result", result is DrawableResult)
    }

    @Test
    fun `coil maps a data uri string and selects the data uri fetcher`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val png = "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFElEQVR4nGP8z8Dwn4GBgYGJ" +
            "AQoAHxcCAk+Uzr4AAAAASUVORK5CYII="
        val data = "data:image/png;base64,$png"
        val loader = ImageLoader.Builder(context)
            .components { add(DataUriFetcher.Factory()) }
            .build()
        val options = Options(context)

        val mapped = loader.components.map(data, options)
        assertTrue("Coil must map a String URL to Uri, got $mapped", mapped is Uri)
        val fetcher = loader.components.newFetcher(mapped, options, loader)?.first
        assertTrue("data URI must select DataUriFetcher, got $fetcher", fetcher is DataUriFetcher)
    }

    @Test
    fun `a real ImageLoader renders the data uri into a bitmap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val png = "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFElEQVR4nGP8z8Dwn4GBgYGJ" +
            "AQoAHxcCAk+Uzr4AAAAASUVORK5CYII="
        val loader = ImageLoader.Builder(context)
            .components { add(DataUriFetcher.Factory()) }
            .build()
        try {
            var result: ImageResult? = null
            val request = ImageRequest.Builder(context)
                .data("data:image/png;base64,$png")
                .allowHardware(false)
                .listener(
                    onSuccess = { _, success -> result = success },
                    onError = { _, error -> result = error },
                )
                .build()
            loader.enqueue(request)
            val deadline = System.currentTimeMillis() + 5_000
            while (result == null && System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(5)
            }
            val finished = result ?: error("ImageLoader did not finish")
            assertTrue("ImageLoader must return a success, got $finished", finished is SuccessResult)
            val drawable = (finished as SuccessResult).drawable
            assertTrue("expected a bitmap drawable, got $drawable", drawable is BitmapDrawable)
            assertEquals(2, (drawable as BitmapDrawable).bitmap.width)
        } finally {
            loader.shutdown()
        }
    }

    @Test
    fun `the factory ignores ordinary http image urls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loader = ImageLoader.Builder(context).build()
        val options = Options(context)
        val mapped = loader.components.map("https://example.com/a.png", options)
        val fetcher = loader.components.newFetcher(mapped, options, loader)?.first
        assertEquals(false, fetcher is DataUriFetcher)
    }
}
