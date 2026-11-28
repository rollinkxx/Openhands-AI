package dev.rollink.chat.service

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.App
import dev.rollink.chat.BackgroundStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * B-12: from Android 12 on, the system can refuse a foreground service started while the app
 * is in the background. The refusal must come back as `false` (so it can be shown to the
 * user) instead of being swallowed by a `runCatching`, and the periodic catch-up worker stays
 * the fallback.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundServiceTest {

    private val app = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `a start the system accepts reports success`() {
        assertTrue(ChatService.start(app))
        assertEquals(
            ChatService::class.java.name,
            shadowOf(app).nextStartedService?.component?.className,
        )
    }

    @Test
    // The platform refuses with ForegroundServiceStartNotAllowedException (an
    // IllegalStateException); the fake context has to throw the same type.
    @Suppress("UseCheckOrError")
    fun `a refused start is reported as false instead of crashing`() {
        val refusing = object : ContextWrapper(app) {
            override fun startForegroundService(service: Intent?): ComponentName? =
                throw IllegalStateException("ForegroundServiceStartNotAllowedException")
        }

        assertFalse("a refused start must be a value, not an exception", ChatService.start(refusing))
    }

    @Test
    fun `a refused start has a user-visible sink`() {
        app.container.repo.noteBackgroundUnavailable()

        val banner = app.container.repo.state.value.banner
        assertTrue("the refusal must be reported, not silent: $banner", banner?.contains("latar") == true)
    }

    @Test
    fun `nothing is started in the background while signed out`() {
        assertFalse(app.container.repo.isSignedIn())

        app.container.onActivityPaused()

        assertNull("no service may start without a session", shadowOf(app).nextStartedService)
    }

    @Test
    fun `pausing the app starts the socket service while still foreground`() {
        val result = app.container.startBackgroundServiceIfAllowed(
            isSignedIn = true,
            backgroundEnabled = true,
        )

        assertEquals(BackgroundStart.STARTED, result)
        assertEquals(
            "onPause must start the service before Android treats the app as background",
            ChatService::class.java.name,
            shadowOf(app).nextStartedService?.component?.className,
        )
    }

    @Test
    fun `pausing does not start the service when background is disabled`() {
        val result = app.container.startBackgroundServiceIfAllowed(
            isSignedIn = true,
            backgroundEnabled = false,
        )

        assertEquals(BackgroundStart.NOT_ALLOWED, result)
        assertNull("the user turned background connection off", shadowOf(app).nextStartedService)
    }
}
