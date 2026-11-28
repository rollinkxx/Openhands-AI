package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #30: search is a mode under the top bar, not a centred dialog. The bar takes the full width,
 * focuses itself, counts its matches and walks through them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ChatSearchUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_764_000_000_000L

    private fun chatState() = ChatUiState(
        phase = Phase.CHAT,
        messages = listOf(
            ChatMessage("m1", "halo pagi", mine = true, timestampMs = now),
            ChatMessage("m2", "halo malam", mine = false, timestampMs = now + 1_000),
            ChatMessage("m3", "tidak cocok", mine = false, timestampMs = now + 2_000),
        ),
        connection = Connection.LIVE,
        conversations = listOf(ConversationMeta("c-1", "Percakapan")),
        activeConversationId = "c-1",
        screen = Screen.CHAT,
    )

    @Test
    fun `chat search opens a full width bar that focuses itself`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(),
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag("chat-search-bar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cari pesan").performClick()

        compose.onNodeWithTag("chat-search-bar").assertIsDisplayed()
        compose.onNodeWithTag("search-input").assertIsFocused()

        val rootBounds = compose.onRoot().getUnclippedBoundsInRoot()
        val barBounds = compose.onNodeWithTag("chat-search-bar").getUnclippedBoundsInRoot()
        val rootWidth = rootBounds.right - rootBounds.left
        val barWidth = barBounds.right - barBounds.left
        assertTrue("the bar must span the screen: $barWidth of $rootWidth", barWidth >= rootWidth - 1.dp)

        // The old centred dialog is gone, not just hidden.
        compose.onNodeWithTag("chat-search-input").assertDoesNotExist()
    }

    @Test
    fun `matches are counted and walked with the arrows`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(),
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Cari pesan").performClick()
        compose.onNodeWithTag("search-input").performTextInput("halo")

        compose.onNodeWithText("1/2").assertIsDisplayed()
        compose.onNodeWithTag("search-next").performClick()
        compose.onNodeWithText("2/2").assertIsDisplayed()
        compose.onNodeWithTag("search-prev").performClick()
        compose.onNodeWithText("1/2").assertIsDisplayed()

        compose.onNodeWithTag("search-input").performTextInput("zzz")
        compose.onNodeWithText("Tidak ada hasil").assertIsDisplayed()
    }

    @Test
    fun `closing the bar clears the query`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(),
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Cari pesan").performClick()
        compose.onNodeWithTag("search-input").performTextInput("halo")
        compose.onNodeWithText("1/2").assertIsDisplayed()

        compose.onNodeWithTag("search-close").performClick()
        compose.onNodeWithTag("chat-search-bar").assertDoesNotExist()

        compose.onNodeWithContentDescription("Cari pesan").performClick()
        compose.onNodeWithText("1/2").assertDoesNotExist()
        compose.onNodeWithText("Cari di percakapan").assertIsDisplayed()
    }

    @Test
    fun `the conversation list uses the same top search bar`() {
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = listOf(
                            ConversationMeta(id = "c-1", title = "Percakapan baru"),
                            ConversationMeta(id = "c-2", title = "Riset kopi"),
                            ConversationMeta(id = "c-3", title = "Rencana rilis"),
                        ),
                        activeConversationId = "c-1",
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

        compose.onNodeWithTag("list-search-bar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Cari percakapan").performClick()
        compose.onNodeWithTag("list-search-bar").assertIsDisplayed()

        compose.onNodeWithTag("search-input").performTextInput("kopi")
        compose.onNodeWithText("1 hasil").assertIsDisplayed()
        compose.onNodeWithText("Riset kopi").assertIsDisplayed()
        compose.onNodeWithText("Rencana rilis").assertDoesNotExist()

        compose.onNodeWithTag("search-close").performClick()
        compose.onNodeWithTag("list-search-bar").assertDoesNotExist()
        compose.onNodeWithText("Rencana rilis").assertIsDisplayed()
    }
}
