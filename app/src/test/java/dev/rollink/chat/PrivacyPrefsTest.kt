package dev.rollink.chat

import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.data.PrivacyPrefs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyPrefsTest {

    private val context = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `privacy switches are off by default`() {
        val prefs = PrivacyPrefs(context, prefsName = "privacy.defaults")

        assertFalse(prefs.secureScreen)
        assertFalse(prefs.hideNotificationPreview)
    }

    @Test
    fun `privacy switches persist`() {
        val prefs = PrivacyPrefs(context, prefsName = "privacy.persist")

        prefs.secureScreen = true
        prefs.hideNotificationPreview = true

        assertTrue(PrivacyPrefs(context, prefsName = "privacy.persist").secureScreen)
        assertTrue(PrivacyPrefs(context, prefsName = "privacy.persist").hideNotificationPreview)
    }
}
