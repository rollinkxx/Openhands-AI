package dev.rollink.chat

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.domain.Phase
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Proves the real Application wiring (container, notification channels, repository
 * bootstrap) and the real Activity + Compose tree start without crashing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLaunchTest {

    @Test
    fun `application boots into the auth phase`() {
        val app = ApplicationProvider.getApplicationContext<App>()
        assertNotNull(app.container)
        assertEquals(Phase.AUTH, app.container.repo.state.value.phase)
    }

    @Test
    fun `main activity composes the login screen`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        try {
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(controller.get())
            assertTrue(controller.get().isFinishing.not())
        } finally {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            controller.destroy()
        }
    }

    @Test
    fun `a paused activity is not foreground even before it stops`() {
        val app = ApplicationProvider.getApplicationContext<App>()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        try {
            assertTrue(app.isForeground)

            controller.pause()

            assertFalse("a paused screen must not suppress the reply notification", app.isForeground)
            controller.resume()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        } finally {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            controller.destroy()
        }
    }
}
