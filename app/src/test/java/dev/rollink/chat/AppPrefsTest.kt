package dev.rollink.chat

import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.data.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppPrefsTest {

    private val context = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `appearance defaults to system theme and normal text`() {
        val prefs = AppPrefs(context, prefsName = "appearance.defaults")

        assertEquals(AppPrefs.ThemeMode.SYSTEM, prefs.themeMode)
        assertEquals(AppPrefs.DEFAULT_FONT_SCALE, prefs.fontScale, 0.0f)
    }

    @Test
    fun `appearance choices persist`() {
        val prefs = AppPrefs(context, prefsName = "appearance.persist")

        prefs.themeMode = AppPrefs.ThemeMode.DARK
        prefs.fontScale = 1.3f

        val reloaded = AppPrefs(context, prefsName = "appearance.persist")
        assertEquals(AppPrefs.ThemeMode.DARK, reloaded.themeMode)
        assertEquals(1.3f, reloaded.fontScale, 0.0f)
    }

    @Test
    fun `onboarding is unseen by default`() {
        val prefs = AppPrefs(context, prefsName = "appearance.onboarding.default")

        assertFalse(prefs.onboardingSeen)
    }

    @Test
    fun `onboarding seen state persists`() {
        val prefs = AppPrefs(context, prefsName = "appearance.onboarding.persist")
        prefs.onboardingSeen = true

        val reloaded = AppPrefs(context, prefsName = "appearance.onboarding.persist")
        assertTrue(reloaded.onboardingSeen)
    }

    @Test
    fun `font scale is clamped to the supported range`() {
        val prefs = AppPrefs(context, prefsName = "appearance.clamp")

        prefs.fontScale = 5f
        assertEquals(AppPrefs.MAX_FONT_SCALE, prefs.fontScale, 0.0f)

        prefs.fontScale = 0.1f
        assertEquals(AppPrefs.MIN_FONT_SCALE, prefs.fontScale, 0.0f)
    }
}
