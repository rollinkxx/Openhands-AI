package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Assert.assertEquals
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

    private fun show(
        meta: ConversationMeta,
        onSetPinned: (String, Boolean) -> Unit = { _, _ -> },
        onSetArchived: (String, Boolean) -> Unit = { _, _ -> },
    ) {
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
                    onSetPinned = onSetPinned,
                    onSetArchived = onSetArchived,
                )
            }
        }
    }

    private fun showAll(vararg metas: ConversationMeta) {
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = metas.toList(),
                        activeConversationId = metas.firstOrNull()?.id,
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

    @Suppress("LongParameterList")
    private fun meta(
        id: String = "c-1",
        preview: String = "",
        updatedAt: Long = 0,
        lastActivity: String = "",
        lastActivityAt: Long = 0,
        executionStatus: String? = null,
        lastReplyAt: Long = 0,
        unread: Boolean = false,
        repoProvider: String? = null,
        repoFullName: String? = null,
        repoBranch: String? = null,
    ) = ConversationMeta(
        id = id,
        title = id,
        preview = preview,
        updatedAt = updatedAt,
        lastActivity = lastActivity,
        lastActivityAt = lastActivityAt,
        activityCount = 2,
        executionStatus = executionStatus,
        lastReplyAt = lastReplyAt,
        unread = unread,
        repoProvider = repoProvider,
        repoFullName = repoFullName,
        repoBranch = repoBranch,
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
    fun `a quiet agent is reported as last active`() {
        show(
            meta(
                preview = "pesan lama",
                updatedAt = now - 600_000,
                lastActivity = "read_file",
                lastActivityAt = now - 300_000,
            ),
        )

        compose.onNodeWithText("Terakhir aktif · 5 mnt").assertIsDisplayed()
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

    @Test
    fun `a waiting agent gets a needs you badge and its own section`() {
        show(
            meta(
                preview = "Setujui langkah ini?",
                updatedAt = now - 1_000,
                executionStatus = "waiting_for_confirmation",
                lastReplyAt = now - 1_000,
                unread = true,
            ),
        )

        compose.onNodeWithTag("conversation-row-c-1")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Status agen: Perlu Anda"))
        compose.onNodeWithTag("agent-pulse-header").assertExists()
        compose.onNodeWithTag("pulse-section-needs-you").assertExists()
        compose.onNodeWithTag("pulse-badge-needs_you", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("pulse-ring-c-1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("pulse-unread-c-1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("pulse-unread-c-1", useUnmergedTree = true)
            .assertContentDescriptionEquals("Balasan baru")
        compose.onNodeWithText("Setujui langkah ini?").assertIsDisplayed()
    }

    @Test
    fun `a connected conversation shows its GitHub repo`() {
        show(
            meta(
                preview = "laporan siap",
                repoProvider = "github",
                repoFullName = "rollinkxx/Openhands-AI",
                repoBranch = "main",
            ),
        )

        compose.onNodeWithText("GitHub · Openhands-AI", substring = true).assertExists()
        compose.onNodeWithTag("repo-chip-c-1", useUnmergedTree = true)
            .assertContentDescriptionEquals("Terhubung ke GitHub: rollinkxx/Openhands-AI")
    }

    @Test
    fun `a conversation without a repo has no repo chip`() {
        show(meta(preview = "tanpa repo"))
        compose.onNodeWithTag("repo-chip-c-1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `pulse filters show only the selected state`() {
        showAll(
            meta(id = "waiting", executionStatus = "waiting_for_confirmation", lastReplyAt = now - 60_000),
            meta(id = "working", executionStatus = "running"),
        )

        compose.onNodeWithTag("pulse-filter-all").assertIsDisplayed()
        compose.onNodeWithTag("pulse-filter-needs").performClick()
        compose.onNodeWithTag("conversation-row-waiting").assertExists()
        compose.onNodeWithTag("conversation-row-working").assertDoesNotExist()

        compose.onNodeWithTag("pulse-filter-working").performClick()
        compose.onNodeWithTag("conversation-row-working").assertExists()
        compose.onNodeWithTag("conversation-row-waiting").assertDoesNotExist()
    }

    @Test
    fun `an error conversation belongs to needs you`() {
        showAll(
            meta(id = "failed", executionStatus = "failed"),
            meta(id = "working", executionStatus = "running"),
        )

        compose.onNodeWithTag("pulse-section-needs-you").assertExists()
        compose.onNodeWithTag("conversation-row-failed").assertExists()
        compose.onNodeWithTag("pulse-badge-error", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `an empty filter offers a way back to all conversations`() {
        showAll(meta(id = "working", executionStatus = "running"))

        compose.onNodeWithTag("pulse-filter-needs").performClick()
        compose.onNodeWithTag("pulse-filter-empty").assertIsDisplayed().performClick()
        compose.onNodeWithTag("conversation-row-working").assertExists()
    }

    @Test
    fun `the pulse header opens the brief`() {
        showAll(meta(id = "waiting", executionStatus = "waiting_for_confirmation", lastReplyAt = now - 60_000))

        compose.onNodeWithTag("agent-pulse-header").assertHasClickAction().performClick()
        compose.onNodeWithTag("pulse-brief-sheet").assertExists()
    }

    @Test
    fun `long press opens pin and archive actions`() {
        var pinned: Boolean? = null
        var archived: Boolean? = null
        show(
            meta(),
            onSetPinned = { _, value -> pinned = value },
            onSetArchived = { _, value -> archived = value },
        )

        compose.onNodeWithTag("conversation-row-c-1").performTouchInput { longClick() }
        compose.onNodeWithText("Sematkan").assertIsDisplayed()
        compose.onNodeWithText("Arsipkan").assertIsDisplayed()

        compose.onNodeWithText("Sematkan").performClick()
        assertEquals(true, pinned)
        compose.onNodeWithText("Arsipkan").assertDoesNotExist()
        assertEquals(null, archived)
    }
}
