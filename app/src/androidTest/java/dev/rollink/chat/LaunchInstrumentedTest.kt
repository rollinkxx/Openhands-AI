package dev.rollink.chat

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cold start on a real device: the app must reach the login screen instead of crashing. */
@RunWith(AndroidJUnit4::class)
class LaunchInstrumentedTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun aFreshInstallLandsOnTheLoginScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("rollink.profile", Context.MODE_PRIVATE)
            .edit().clear().commit()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("Masuk dengan token OpenHands Anda")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
