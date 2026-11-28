package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #33: a row shows the final message when there is one, and a humanised live status while the
 * agent is still working. Raw commands never reach the list.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ConversationListLiveTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis()

    private fun show(meta: ConversationMeta) {
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = listOf(meta),
                        activeConversationId = meta.id,
                    ),
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = {},
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }
    }

    private fun meta(preview: String = "", updatedAt: Long = 0, lastActivity: String = "", lastActivityAt: Long = 0) =
        ConversationMeta(
            id = "c-1",
            title = "Percakapan",
            preview = preview,
            updatedAt = updatedAt,
            lastActivity = lastActivity,
            lastActivityAt = lastActivityAt,
            activityCount = 2,
        )

    @Test
    fun `a working agent replaces the stale preview with a humanised status`() {
        show(
            meta(
                preview = "pesan lama",
                updatedAt = now - 180_000,
                lastActivity = "execute_bash",
                lastActivityAt = now - 60_000,
            ),
        )

        compose.onNodeWithText("Menjalankan perintah · 1 mnt").assertIsDisplayed()
        compose.onNodeWithText("pesan lama").assertDoesNotExist()
        compose.onNodeWithTag("list-agent-active", useUnmergedTree = true).assertExists()
        // No raw command leaks into the row.
        compose.onNodeWithText("execute_bash").assertDoesNotExist()
    }

    @Test
    fun `a quiet agent is reported as still working`() {
        show(
            meta(
                preview = "pesan lama",
                updatedAt = now - 600_000,
                lastActivity = "read_file",
                lastActivityAt = now - 300_000,
            ),
        )

        compose.onNodeWithText("Masih bekerja… · 5 mnt").assertIsDisplayed()
    }

    @Test
    fun `the final message wins over an older activity`() {
        show(
            meta(
                preview = "laporan sudah siap",
                updatedAt = now - 10_000,
                lastActivity = "terminal",
                lastActivityAt = now - 120_000,
            ),
        )

        compose.onNodeWithText("laporan sudah siap").assertIsDisplayed()
        compose.onNodeWithText("Menjalankan perintah · 2 mnt").assertDoesNotExist()
        compose.onNodeWithTag("list-agent-active", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a working agent without a tool label waits for the reply`() {
        show(meta(preview = "pesan lama", updatedAt = now - 5_000, lastActivityAt = now - 5_000))

        compose.onNodeWithText("Menunggu balasan…").assertIsDisplayed()
        compose.onNodeWithText("pesan lama").assertDoesNotExist()
    }
}
