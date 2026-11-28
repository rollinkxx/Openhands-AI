package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.RollinkTheme
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The transcript's day separators and the automatic history page at the top. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ChatTranscriptUxTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun noon(daysAgo: Long): Long =
        LocalDate.now(zone).minusDays(daysAgo).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun state(messages: List<ChatMessage>, moreHistory: Boolean = false) = ChatUiState(
        phase = Phase.CHAT,
        messages = messages,
        connection = Connection.LIVE,
        conversations = listOf(ConversationMeta("c-1", "Percakapan")),
        activeConversationId = "c-1",
        screen = Screen.CHAT,
        moreHistoryAvailable = moreHistory,
    )

    private fun longTranscript(count: Int, moreHistory: Boolean = false) = state(
        (1..count).map { index ->
            ChatMessage(
                id = "m$index",
                text = "pesan $index",
                mine = index % 2 == 0,
                timestampMs = noon(0) + index * 1_000L,
            )
        },
        moreHistory,
    )

    @Test
    fun `two days get a separator each`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state(
                        listOf(
                            ChatMessage("old", "kemarin", mine = true, timestampMs = noon(1)),
                            ChatMessage("new", "hari ini", mine = false, timestampMs = noon(0)),
                        ),
                    ),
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
        compose.waitForIdle()

        compose.onNodeWithText("KEMARIN").assertIsDisplayed()
        compose.onNodeWithText("HARI INI").assertIsDisplayed()
    }

    @Test
    fun `one day gets exactly one separator`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state(
                        listOf(
                            ChatMessage("a", "pagi", mine = true, timestampMs = noon(0) - 3_600_000L),
                            ChatMessage("b", "siang", mine = false, timestampMs = noon(0)),
                        ),
                    ),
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
        compose.waitForIdle()

        compose.onAllNodesWithText("HARI INI").assertCountEquals(1)
    }

    @Test
    fun `reaching the top loads older history once`() {
        val listState = LazyListState()
        var calls = 0
        var chat by mutableStateOf(longTranscript(40, moreHistory = true))
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chat,
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                    onLoadOlder = { calls++ },
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()

        compose.runOnIdle {
            assertFalse("the transcript opens at the bottom", listState.canScrollForward)
            assertEquals(0, calls)
        }

        kotlinx.coroutines.runBlocking { listState.scrollToItem(0) }
        compose.waitForIdle()
        assertEquals("reaching the top loads one page", 1, calls)

        // A page that has not arrived yet must not be requested again by a recomposition.
        compose.runOnIdle { chat = chat.copy(streamingText = "masih memuat") }
        compose.waitForIdle()
        assertEquals("the same top position must not load twice", 1, calls)
    }

    @Test
    fun `scrolling away and back keeps the newest bubble rendered`() {
        val listState = LazyListState()
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = longTranscript(40),
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()

        kotlinx.coroutines.runBlocking { listState.scrollToItem(0) }
        compose.waitForIdle()
        compose.onNodeWithText("pesan 1").assertIsDisplayed()

        kotlinx.coroutines.runBlocking {
            listState.scrollToItem(listState.layoutInfo.totalItemsCount - 1)
        }
        compose.waitForIdle()
        compose.onNodeWithText("pesan 40").assertIsDisplayed()
    }

    @Test
    fun `scrolling away from the top allows the next page`() {
        val listState = LazyListState()
        var calls = 0
        var chat by mutableStateOf(longTranscript(40, moreHistory = true))
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chat,
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                    onLoadOlder = { calls++ },
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()

        kotlinx.coroutines.runBlocking { listState.scrollToItem(0) }
        compose.waitForIdle()
        assertEquals(1, calls)

        // The page arrived: the transcript grew, which clears the in-flight guard.
        compose.runOnIdle {
            chat = chat.copy(
                messages = listOf(
                    ChatMessage("loaded-page", "halaman lama", mine = true, timestampMs = noon(0) - 60_000L),
                ) + chat.messages,
            )
        }
        compose.waitForIdle()

        kotlinx.coroutines.runBlocking { listState.scrollToItem(20) }
        compose.waitForIdle()
        kotlinx.coroutines.runBlocking { listState.scrollToItem(0) }
        compose.waitForIdle()
        assertEquals("a new approach to the top loads the next page", 2, calls)
    }

    @Test
    fun `messages that arrive while the reader is scrolled up get a divider`() {
        val listState = LazyListState()
        var chat by mutableStateOf(longTranscript(30))
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chat,
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("scroll-to-bottom").assertDoesNotExist()

        // Reading up turns following off, which is what makes the next replies "new".
        compose.onNodeWithText("pesan 30").performTouchInput { swipeDown() }
        compose.waitForIdle()
        compose.onNodeWithTag("scroll-to-bottom").assertExists()

        compose.runOnIdle {
            chat = chat.copy(
                messages = chat.messages + (1..25).map { index ->
                    ChatMessage(
                        id = "late-$index",
                        text = "pesan baru $index",
                        mine = false,
                        timestampMs = noon(0) + (30 + index) * 1_000L,
                    )
                },
            )
        }
        compose.waitForIdle()

        // The badge counts exactly the messages the divider precedes.
        compose.onNodeWithContentDescription("Ke pesan terbaru, 25 pesan baru").assertExists()

        // Land on the first new row: still scrollable, so following stays off and the divider
        // is part of the composed slot.
        kotlinx.coroutines.runBlocking {
            listState.scrollToItem(listState.layoutInfo.totalItemsCount - 25)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("scroll-to-bottom").assertExists()
        compose.onNodeWithTag("unread-divider").assertExists()
        compose.onNodeWithText("Pesan baru").assertExists()
    }
}
