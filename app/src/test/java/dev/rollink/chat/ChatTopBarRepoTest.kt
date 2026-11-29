package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import dev.rollink.chat.ui.RollinkTheme
import dev.rollink.chat.ui.components.ChatHeaderState
import dev.rollink.chat.ui.components.ChatTopBar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ChatTopBarRepoTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(repoProvider: String?, repoFullName: String?) {
        compose.setContent {
            RollinkTheme {
                ChatTopBar(
                    header = ChatHeaderState(
                        title = "Percakapan",
                        subtitle = "Siap",
                        conversationId = "c-1",
                        contextWindow = 0,
                        perTurnToken = 0,
                        agentRunning = false,
                        agentPaused = false,
                        agentActionBusy = false,
                        showTyping = false,
                        repoProvider = repoProvider,
                        repoFullName = repoFullName,
                        repoBranch = "main",
                    ),
                    onBack = {},
                    onOpenSettings = {},
                    onPauseAgent = {},
                    onResumeAgent = {},
                    onContextClick = {},
                    onSearch = {},
                )
            }
        }
    }

    @Test
    fun `the header names the connected GitHub repository`() {
        show("github", "rollinkxx/Openhands-AI")
        compose.onNodeWithText("GitHub · Openhands-AI", substring = true).assertExists()
        compose.onNodeWithTag("repo-chip-header", useUnmergedTree = true)
            .assertContentDescriptionEquals("Terhubung ke GitHub: rollinkxx/Openhands-AI")
    }

    @Test
    fun `the header says when no repository is connected`() {
        show(null, null)
        compose.onNodeWithText("Tanpa repo").assertExists()
        compose.onNodeWithTag("repo-none-header", useUnmergedTree = true)
            .assertContentDescriptionEquals("Tidak terhubung ke repo")
    }
}
