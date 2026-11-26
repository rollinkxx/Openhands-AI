package dev.rollink.chat.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil.fetch.DrawableResult
import coil.request.Options
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
}
