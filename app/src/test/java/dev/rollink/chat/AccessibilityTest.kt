package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Accessibility as a test, not an opinion: every tappable node must be announced, and every
 * target must be at least 48dp so a thumb can hit it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class AccessibilityTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_764_000_000_000L

    private fun chatState() = ChatUiState(
        phase = Phase.CHAT,
        messages = listOf(
            ChatMessage("m1", "assalamu'alaikum", mine = true, timestampMs = now, state = SendState.SENT),
            ChatMessage("m2", "Wa'alaikumussalam.", mine = false, timestampMs = now + 60_000),
            ChatMessage(
                "a1",
                "membaca berkas",
                mine = false,
                timestampMs = now + 90_000,
                kind = MessageKind.ACTIVITY,
            ),
        ),
        connection = Connection.LIVE,
        subtitle = "agen otonom",
        sandboxStatus = "RUNNING",
        executionStatus = "idle",
        conversations = listOf(ConversationMeta("c-1", "Percakapan")),
        activeConversationId = "c-1",
        screen = Screen.CHAT,
    )

    private fun listState() = ChatUiState(
        phase = Phase.CHAT,
        screen = Screen.LIST,
        conversations = listOf(
            ConversationMeta(
                "waiting",
                "Menunggu",
                preview = "Setujui langkah ini",
                executionStatus = "waiting_for_confirmation",
                lastReplyAt = now - 60_000,
            ),
            ConversationMeta("working", "Bekerja", preview = "Mengerjakan tes", executionStatus = "running"),
        ),
        activeConversationId = "waiting",
    )

    @Test
    fun `the conversation list has no silent tap targets`() {
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = listState(),
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = {},
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }

        val silent = clickables(compose.onRoot().fetchSemanticsNode())
            .filter { it.label().isBlank() }

        assertTrue("tappable without a label: ${silent.map { it.boundsInRoot }}", silent.isEmpty())
    }

    @Test
    fun `the conversation list survives a 200 percent font scale`() {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                RollinkTheme {
                    ConversationListScreen(
                        state = listState(),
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

        compose.onNodeWithTag("agent-pulse-header").assertExists()
        compose.onNodeWithTag("pulse-filter-needs").assertExists()
        compose.onNodeWithTag("conversation-row-waiting").assertExists()
    }

    @Test
    fun `every tappable element carries text or a content description`() {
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

        val silent = clickables(compose.onRoot().fetchSemanticsNode())
            .filter { it.label().isBlank() }

        assertTrue("tappable without a label: ${silent.map { it.boundsInRoot }}", silent.isEmpty())
    }

    @Test
    fun `every tappable target is at least 48dp in both directions`() {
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

        val density = ApplicationProvider.getApplicationContext<android.content.Context>()
            .resources.displayMetrics.density
        val tooSmall = clickables(compose.onRoot().fetchSemanticsNode()).filter { node ->
            val bounds = node.boundsInRoot
            bounds.height / density < 47.5f || bounds.width / density < 47.5f
        }

        assertTrue(
            "targets under 48dp: " + tooSmall.map {
                "${it.label()} ${it.boundsInRoot.width / density}x" +
                    "${it.boundsInRoot.height / density}dp"
            },
            tooSmall.isEmpty(),
        )
    }

    @Test
    fun `the chat screen survives a 200 percent font scale`() {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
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
        }

        compose.onNodeWithTag("settings-title").assertExists()
        compose.onNodeWithContentDescription("Lampirkan berkas").assertExists()
        compose.onNodeWithText("Ketik pesan").assertExists()
        compose.onNodeWithText("assalamu'alaikum").assertExists()
    }

    private fun clickables(node: SemanticsNode): List<SemanticsNode> =
        (listOf(node) + node.children.flatMap { clickables(it) })
            .filter { it.config.contains(SemanticsActions.OnClick) }

    private fun SemanticsNode.label(): String =
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty() +
            config.getOrNull(SemanticsProperties.Text)?.joinToString(" ").orEmpty()
}
