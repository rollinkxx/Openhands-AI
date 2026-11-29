package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import dev.rollink.chat.ui.OnboardingScreen
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class OnboardingTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(fontScale: Float = 1f, onDone: () -> Unit = {}) {
        compose.setContent {
            RollinkTheme(fontScale = fontScale) {
                OnboardingScreen(onDone = onDone)
            }
        }
    }

    @Test
    fun `first page explains the product and can be skipped`() {
        var done = 0
        show(onDone = { done++ })

        compose.onNodeWithTag("onboarding-page-0").assertExists()
        compose.onNodeWithTag("onboarding-skip").assertIsDisplayed().performClick()

        assertEquals(1, done)
    }

    @Test
    fun `next and back move between pages`() {
        show()

        compose.onNodeWithTag("onboarding-next").performClick()
        compose.onNodeWithTag("onboarding-page-1").assertExists()

        compose.onNodeWithTag("onboarding-back").performClick()
        compose.onNodeWithTag("onboarding-page-0").assertExists()
    }

    @Test
    fun `the last page finishes onboarding`() {
        var done = 0
        show(onDone = { done++ })

        compose.onNodeWithTag("onboarding-next").performClick()
        compose.onNodeWithTag("onboarding-next").performClick()
        compose.onNodeWithTag("onboarding-start").assertIsDisplayed().performClick()

        assertEquals(1, done)
    }

    @Test
    fun `the primary action survives a two hundred percent font scale`() {
        show(fontScale = 2f)

        compose.onNodeWithTag("onboarding-next").assertIsDisplayed().assertHasClickAction()
    }
}
