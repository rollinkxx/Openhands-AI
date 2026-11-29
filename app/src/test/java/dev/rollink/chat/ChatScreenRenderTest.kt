package dev.rollink.chat

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.domain.AgentProgress
import dev.rollink.chat.domain.AgentRunPhase
import dev.rollink.chat.domain.AgentTask
import dev.rollink.chat.domain.AgentTaskStatus
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.LightPalette
import dev.rollink.chat.ui.RollinkTheme
import dev.rollink.chat.ui.SettingsDialog
import dev.rollink.chat.ui.components.ChatComposer
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real screens on the JVM (no device needed) and writes PNGs to
 * app/build/reports/screens so layout regressions are visible, not guessed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ChatScreenRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_764_000_000_000L
    private val memorySample = "# Memori\n- suka jawaban ringkas\n- bahasa Indonesia"

    private fun chatState(execution: String? = "idle", sandbox: String? = "RUNNING") = ChatUiState(
        phase = Phase.CHAT,
        messages = listOf(
            ChatMessage("m1", "assalamu'alaikum", mine = true, timestampMs = now, state = SendState.SENT),
            ChatMessage(
                "m2",
                "Wa'alaikumussalam. Saya siap membantu.\nApa yang ingin dikerjakan hari ini?",
                mine = false,
                timestampMs = now + 60_000,
            ),
        ),
        connection = Connection.LIVE,
        subtitle = "agen otonom",
        sandboxStatus = sandbox,
        executionStatus = execution,
        conversations = listOf(ConversationMeta("c-1", "Percakapan")),
        activeConversationId = "c-1",
        screen = Screen.CHAT,
    )

    private fun longChat(count: Int = 40) = ChatUiState(
        phase = Phase.CHAT,
        messages = (1..count).map { index ->
            ChatMessage(
                id = "m$index",
                text = "pesan $index",
                mine = index % 2 == 0,
                timestampMs = now + index * 60_000L,
                state = SendState.SENT,
            )
        },
        connection = Connection.LIVE,
        conversations = listOf(ConversationMeta("c-1", "Percakapan")),
        activeConversationId = "c-1",
        screen = Screen.CHAT,
    )

    @Test
    fun `opening a long transcript lands on the newest message`() {
        val listState = LazyListState()
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = longChat(), onSend = {}, onDraftChange = {}, onResend = {},
                    onOpenSettings = {}, onDismissBanner = {}, onStartFresh = {}, onBack = {},
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()
        // canScrollForward stays true while any row is still below the fold. The list starts
        // with the date chip, so the old rows.lastIndex target stopped one message short.
        compose.runOnIdle {
            assertFalse(
                "list must land at the bottom, first visible=${listState.firstVisibleItemIndex}",
                listState.canScrollForward,
            )
        }
    }

    @Test
    fun `a send keeps the newest bubble visible when the keyboard resizes the list`() {
        var state by mutableStateOf(longChat(count = 12))
        var height by mutableStateOf(320.dp)
        val listState = LazyListState()
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state, onSend = {}, onDraftChange = {}, onResend = {},
                    onOpenSettings = {}, onDismissBanner = {}, onStartFresh = {}, onBack = {},
                    modifier = Modifier.height(height),
                    listState = listState,
                )
            }
        }
        compose.waitForIdle()

        // The user sends while the keyboard is up: the list is shorter, and the effect that
        // follows the transcript must land on the new bubble instead of staying where it was.
        state = state.copy(
            messages = state.messages + ChatMessage(
                id = "local-new",
                text = "pesan baru saja dikirim",
                mine = true,
                timestampMs = now + 13 * 60_000L,
                state = SendState.SENDING,
            ),
            sending = true,
        )
        height = 180.dp
        compose.waitForIdle()

        compose.runOnIdle {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            // The cramped viewport keeps canScrollForward true for a tall bubble, so the
            // honest check is "the newest row is the one being rendered".
            assertTrue(
                "the send must scroll to the newest row: last visible=$lastVisible " +
                    "of ${info.totalItemsCount}",
                lastVisible == info.totalItemsCount - 1,
            )
        }
    }

    @Test
    fun `composer is visible at the bottom of the chat`() {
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
        compose.onNodeWithText("Ketik pesan").assertIsDisplayed()
        val root = compose.onRoot().fetchSemanticsNode()
        val mic = compose.onNodeWithContentDescription("Lampirkan berkas").fetchSemanticsNode()
        val gap = root.size.height - mic.boundsInRoot.bottom
        assertTrue(
            "composer must stay inside the screen: mic=${mic.boundsInRoot} root=${root.size}",
            gap >= 0,
        )
        assertTrue(
            "composer needs its bottom margin: mic=${mic.boundsInRoot} root=${root.size} gap=$gap",
            gap >= 12,
        )
        shoot("chat-idle")
    }

    @Test
    fun `composer shows attachment chips and removes the chosen one`() {
        var removed: Int? = null
        val attachment = OutgoingAttachment(
            name = "catatan.txt",
            mimeType = "text/plain",
            bytes = "halo".toByteArray(),
            isImage = false,
        )
        compose.setContent {
            RollinkTheme {
                ChatComposer(
                    value = "",
                    attachments = listOf(attachment),
                    onValueChange = {},
                    onSend = {},
                    onRemoveAttachment = { removed = it },
                )
            }
        }

        compose.onNodeWithText("catatan.txt").assertIsDisplayed()
        compose.onNodeWithTag("attach-button").assertIsDisplayed()
        compose.onNodeWithTag("attachment-remove").performClick()
        assertEquals(0, removed)
    }

    @Test
    fun `agent reasoning is a chip that opens the full text in a sheet`() {
        val full = "Saya perlu membaca berkas.\nLalu menjalankan tes.\nTerakhir menulis laporan."
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "t1",
                    text = full,
                    mine = false,
                    timestampMs = now,
                    kind = MessageKind.THINKING,
                ),
                ChatMessage("r1", "Selesai.", mine = false, timestampMs = now + 1_000),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        // The transcript only carries a compact trigger; the reasoning never takes up rows.
        compose.onNodeWithTag("thinking-chip").assertIsDisplayed()
        compose.onNodeWithText(full).assertDoesNotExist()
        compose.onNodeWithTag("thinking-dialog").assertDoesNotExist()

        compose.onNodeWithTag("thinking-chip").performClick()
        compose.onNodeWithTag("thinking-dialog").assertIsDisplayed()
        compose.onNodeWithTag("thinking-body").assertIsDisplayed()
        compose.onNodeWithText(full).assertIsDisplayed()
        shoot("chat-thinking-sheet")

        compose.onNodeWithText("Tutup").performClick()
        compose.onNodeWithTag("thinking-dialog").assertDoesNotExist()
        compose.onNodeWithText(full).assertDoesNotExist()
    }

    @Test
    fun `the reasoning sheet copies the redacted text`() {
        val full = "Periksa token ghp_abcdefgh12345678 lalu lanjutkan."
        val state = chatState().copy(
            messages = listOf(
                ChatMessage("t1", full, mine = false, timestampMs = now, kind = MessageKind.THINKING),
                ChatMessage("r1", "Selesai.", mine = false, timestampMs = now + 1_000),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("thinking-chip").performClick()
        compose.onNodeWithText("Salin").performClick()
        assertEquals(
            "Periksa token [redacted-key] lalu lanjutkan.",
            clipboardText(),
        )
        compose.onNodeWithText("Penalaran disalin").assertIsDisplayed()
    }

    @Test
    fun `reasoning stays closed while the agent streams`() {
        val reasoning = "Saya perlu memeriksa dua berkas dulu."
        val state = chatState().copy(
            streamingText = "Jawaban sedang mengalir",
            streamingActive = true,
            sending = false,
            messages = listOf(
                ChatMessage("m1", "kerjakan", mine = true, timestampMs = now),
                ChatMessage(
                    "t1",
                    reasoning,
                    mine = false,
                    timestampMs = now + 60_000,
                    kind = MessageKind.THINKING,
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("thinking-chip").assertIsDisplayed()
        compose.onNodeWithTag("thinking-dialog").assertDoesNotExist()
        compose.onNodeWithText(reasoning).assertDoesNotExist()
        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `the streaming bubble has no caret pointer`() {
        val state = chatState().copy(
            streamingText = "Jawaban sedang mengalir",
            streamingActive = true,
            sending = false,
            messages = listOf(
                ChatMessage("m1", "kerjakan", mine = true, timestampMs = now),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithText("Jawaban sedang mengalir").assertIsDisplayed()
        compose.onNodeWithText("Jawaban sedang mengalir\u258D").assertDoesNotExist()
        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `header shows the running state`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(execution = "running"),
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
        compose.onNodeWithText("berpikir…").assertIsDisplayed()
        shoot("chat-running")
    }

    @Test
    fun `the header dot reports a live connection`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState().copy(connection = Connection.LIVE, restHealthy = true),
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

        compose.onNodeWithTag("connection-dot", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Status koneksi: tersambung real-time").assertExists()
    }

    @Test
    fun `the header says no realtime when only REST works`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState().copy(connection = Connection.OFFLINE, restHealthy = true),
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

        compose.onNodeWithText("tanpa realtime").assertIsDisplayed()
        compose.onNodeWithContentDescription("Status koneksi: tidak terhubung").assertExists()
    }

    @Test
    fun `waiting for the agent never claims the user must act`() {
        val state = chatState(execution = "queued").copy(
            agentProgress = AgentProgress(phase = AgentRunPhase.WAITING, activity = "Menunggu agen"),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithText("Menunggu agen").assertIsDisplayed()
        compose.onNodeWithText("Menunggu tindakan Anda").assertDoesNotExist()
        compose.onNodeWithTag("agent-progress-dots", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `waiting for confirmation asks the user to act`() {
        val state = chatState(execution = "waiting_for_confirmation").copy(
            agentProgress = AgentProgress(phase = AgentRunPhase.WAITING_USER),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithText("Menunggu tindakan Anda").assertIsDisplayed()
        compose.onNodeWithTag("agent-progress-dots", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `sending alone does not pretend the agent is typing`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage("m1", "halo", mine = true, timestampMs = now, state = SendState.SENDING),
            ),
            sending = true,
            streamingActive = false,
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `conversation list renders rows`() {
        val state = ChatUiState(
            phase = Phase.CHAT,
            conversations = listOf(
                ConversationMeta("c-1", "Riset pasar", "hasil riset siap", now),
                ConversationMeta("c-2", "Percakapan baru", "", now - 90_000),
            ),
            activeConversationId = "c-1",
            screen = Screen.LIST,
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = state,
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = {},
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }
        compose.onNodeWithText("Agentic AI").assertIsDisplayed()
        compose.onNodeWithText("Riset pasar").assertIsDisplayed()
        shoot("conversation-list")
    }

    @Test
    fun `settings show the shared memory from the account`() {
        val state = ChatUiState(
            phase = Phase.CHAT,
            signedInAs = "p@example.com",
            sandboxStatus = "RUNNING",
            memoryEnabled = true,
            memoryContext = memorySample,
        )
        compose.setContent {
            RollinkTheme {
                SettingsDialog(
                    state = state,
                    onDismiss = {},
                    onToggleBackground = {},
                    onLogout = {},
                    onStartFresh = {},
                    onRefresh = {},
                    onToggleMemory = {},
                )
            }
        }
        compose.onNodeWithText("Memori bersama").assertExists()
        compose.onNodeWithText("Isi memori · ${memorySample.length} karakter").assertExists()
        compose.onNodeWithText(memorySample).assertExists()
    }

    @Test
    fun `long memory is shown as an excerpt`() {
        val longMemory = (1..120).joinToString("\n") { "- fakta nomor $it tentang pengguna" }
        compose.setContent {
            RollinkTheme {
                SettingsDialog(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        signedInAs = "p@example.com",
                        memoryEnabled = true,
                        memoryContext = longMemory,
                    ),
                    onDismiss = {},
                    onToggleBackground = {},
                    onLogout = {},
                    onStartFresh = {},
                    onRefresh = {},
                    onToggleMemory = {},
                )
            }
        }
        compose.onNodeWithText("Isi memori · ${longMemory.length} karakter (cuplikan)").assertExists()
        compose.onNodeWithText(longMemory).assertDoesNotExist()
    }

    @Test
    fun `settings are grouped and diagnostics stay collapsed`() {
        compose.setContent {
            RollinkTheme {
                SettingsDialog(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        signedInAs = "p@example.com",
                        connection = Connection.LIVE,
                        sandboxStatus = "RUNNING",
                        conversationId = "c-1234567890",
                    ),
                    onDismiss = {},
                    onToggleBackground = {},
                    onLogout = {},
                    onStartFresh = {},
                    onRefresh = {},
                    onToggleMemory = {},
                )
            }
        }

        compose.onNodeWithText("Akun").assertExists()
        compose.onNodeWithText("Preferensi").assertExists()
        compose.onNodeWithText("Bantuan & Tentang").assertExists()
        compose.onNodeWithText("Tetap terhubung di latar").assertExists()

        // Diagnostics must not dominate: they are one tap away inside "Tentang".
        compose.onNodeWithText("Versi").assertDoesNotExist()
        compose.onNodeWithText("Sandbox").assertDoesNotExist()

        compose.onNodeWithTag("settings-about").performClick()

        compose.onNodeWithText("Versi").assertExists()
        compose.onNodeWithText("Sandbox").assertExists()
        compose.onNodeWithText("Koneksi").assertExists()
        compose.onNodeWithText("Percakapan").assertExists()
    }

    @Test
    fun `settings keep the session actions reachable but out of the way`() {
        var refreshed = 0
        var fresh = 0
        compose.setContent {
            RollinkTheme {
                SettingsDialog(
                    state = ChatUiState(phase = Phase.CHAT, signedInAs = "p@example.com"),
                    onDismiss = {},
                    onToggleBackground = {},
                    onLogout = {},
                    onStartFresh = { fresh++ },
                    onRefresh = { refreshed++ },
                    onToggleMemory = {},
                )
            }
        }

        compose.onNodeWithText("Sinkronkan").performClick()
        compose.onNodeWithText("Sesi baru").performClick()

        assertEquals(1, refreshed)
        assertEquals(1, fresh)
        compose.onNodeWithText("Keluar").assertExists()
    }

    private fun clipboardText(): String {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(ClipboardManager::class.java)
        return manager.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
    }

    @Test
    fun `long press opens text selection and copies everything on demand`() {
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

        compose.onNodeWithText("assalamu'alaikum").performTouchInput { longClick() }

        compose.onNodeWithText("Salin pesan").assertIsDisplayed()
        compose.onNodeWithText(
            "Teks pesan bisa diseleksi. Ketuk Salin semua untuk menyalin seluruh pesan.",
        ).assertIsDisplayed()
        compose.onNodeWithTag("message-copy-preview").assertIsDisplayed()

        compose.onNodeWithText("Salin semua").performClick()
        assertEquals("assalamu'alaikum", clipboardText())
        compose.onNodeWithText("Pesan disalin").assertIsDisplayed()
    }

    @Test
    fun `selection sheet closes without copying`() {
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

        compose.onNodeWithText("assalamu'alaikum").performTouchInput { longClick() }
        compose.onNodeWithText("Tutup").performClick()

        assertEquals("", clipboardText())
    }

    @Test
    fun `streaming text is replaced by the durable message without a duplicate`() {
        val live = chatState(execution = "running").copy(
            streamingActive = true,
            streamingText = "Two failures to fix",
        )
        val state = mutableStateOf(live)
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state.value,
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
        compose.onNodeWithText("Two failures to fix", substring = true).assertExists()

        state.value = live.copy(
            streamingActive = false,
            streamingText = "",
            messages = live.messages + ChatMessage(
                "final-1",
                "Two failures to fix",
                mine = false,
                timestampMs = now + 240_000,
            ),
        )
        compose.waitForIdle()

        assertEquals(
            "the durable message must replace the streaming copy",
            1,
            compose.onAllNodesWithText("Two failures to fix", substring = true).fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `opening a long conversation lands on the newest message at once`() {
        val many = (1..60).map { i ->
            ChatMessage("m$i", "pesan ke-$i", mine = i % 2 == 1, timestampMs = now + i * 1_000L)
        }
        // No animation clock: only an instant jump can already show the last row here.
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                RollinkTheme {
                    ChatScreen(
                        state = chatState().copy(messages = many),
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
            compose.mainClock.advanceTimeByFrame()

            compose.onNodeWithText("pesan ke-60").assertIsDisplayed()
        } finally {
            // The test clock is shared; leaving it stopped hangs the next animated screen.
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `settings show the crash report the app wrote and can delete it`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = dev.rollink.chat.util.CrashReporter.reportsDir(context).apply { mkdirs() }
        java.io.File(dir, "crash-20260101-000001-000.txt").writeText(
            "versi=0.4.4 (22) sdk=34\nthread=main\nerror=java.lang.IllegalStateException\n" +
                "java.lang.IllegalStateException: rusak",
        )
        compose.setContent {
            RollinkTheme {
                SettingsDialog(
                    state = ChatUiState(phase = Phase.CHAT, signedInAs = "p@example.com"),
                    onDismiss = {},
                    onToggleBackground = {},
                    onLogout = {},
                    onStartFresh = {},
                    onRefresh = {},
                    onToggleMemory = {},
                )
            }
        }

        compose.onNodeWithText("Laporkan masalah").performClick()

        compose.onNodeWithText("Laporan masalah").assertExists()
        compose.onNodeWithText("java.lang.IllegalStateException", substring = true).assertExists()
        compose.onNodeWithText("Token, email, dan nilai panjang yang mirip kunci sudah dihapus otomatis.")
            .assertExists()

        compose.onNodeWithText("Hapus").performClick()

        compose.onNodeWithText("Tidak ada laporan crash yang tersimpan", substring = true).assertExists()
        assertTrue("report file must be gone", dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun `the title opens the settings content directly`() {
        var settings = 0
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(),
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = { settings++ },
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag("settings-title").performClick()

        assertEquals("no intermediate menu", 1, settings)
        // The old menu is gone, so nothing else may capture the click.
        compose.onNodeWithText("Pengaturan").assertDoesNotExist()
        // The title itself is the only settings entry point; no icon competes with it.
        compose.onNodeWithContentDescription("Buka pengaturan").assertDoesNotExist()
    }

    @Test
    fun `agent activity is summarised in one chip instead of a bubble`() {
        val state = chatState().copy(
            messages = chatState().messages + ChatMessage(
                id = "a1",
                text = "membaca berkas",
                mine = false,
                timestampMs = now + 120_000,
                kind = MessageKind.ACTIVITY,
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("activity-chip").assertIsDisplayed()
        compose.onNodeWithText("1 aktivitas · membaca berkas").assertIsDisplayed()
    }

    @Test
    fun `the live indicator is gone once the agent replied`() {
        val replied = chatState().copy(streamingActive = true, sending = true)
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = replied,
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

        // Last message is the agent's, so nothing is being awaited.
        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `the live indicator shows while the agent still owes a reply`() {
        val waiting = chatState().copy(
            messages = listOf(
                ChatMessage("m1", "halo", mine = true, timestampMs = now, state = SendState.SENT),
            ),
            streamingActive = true,
            sending = true,
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = waiting,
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

        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `restored draft is shown in the composer`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState().copy(draft = "setengah kalimat"),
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

        compose.onNodeWithText("setengah kalimat").assertIsDisplayed()
    }

    @Test
    fun `typing is reported so it can be saved`() {
        val typed = mutableListOf<String>()
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState(),
                    onSend = {},
                    onDraftChange = { typed += it },
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("draf")

        assertEquals(listOf("draf"), typed)
    }

    @Test
    fun `sending a message ends the typing session`() {
        val sent = mutableListOf<String>()
        // The composer is state-driven, exactly like the repository-backed draft.
        val draft = androidx.compose.runtime.mutableStateOf("")
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState().copy(draft = draft.value),
                    onSend = { sent += it },
                    onDraftChange = { draft.value = it },
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("halo")
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithContentDescription("Kirim").performClick()

        assertEquals(listOf("halo"), sent)
        // No focus means no IME: the keyboard must not stay over the reply.
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
    }

    @Test
    fun `a delivered bubble next to its server copy is drawn once`() {
        val text = "halo"
        val local = ChatMessage(
            id = "local-1",
            text = text,
            mine = true,
            timestampMs = 1_700_000_000_000L,
            state = SendState.SENT,
        )
        val server = ChatMessage(
            id = "evt-1",
            text = text,
            mine = true,
            timestampMs = 1_700_000_002_000L,
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = ChatUiState(phase = Phase.CHAT, messages = listOf(local, server)),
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

        assertEquals(1, compose.onAllNodesWithText(text).fetchSemanticsNodes().size)
    }

    @Test
    fun `activity chip and reasoning share the transcript and open the activity list`() {
        val reasoning = "All committed, working tree clean. Now the final report. Must include " +
            "the outstanding tasks, the forensic findings and the emulator evidence."
        val state = chatState().copy(
            streamingActive = false,
            messages = listOf(
                ChatMessage("m1", "selesaikan audit", mine = true, timestampMs = now),
                ChatMessage(
                    "t1",
                    reasoning,
                    mine = false,
                    timestampMs = now + 60_000,
                    kind = MessageKind.THINKING,
                ),
                ChatMessage(
                    "a1",
                    "membaca berkas",
                    mine = false,
                    timestampMs = now + 120_000,
                    kind = MessageKind.ACTIVITY,
                    detail = "src/main/App.kt",
                ),
                ChatMessage(
                    "a2",
                    "menjalankan tes",
                    mine = false,
                    timestampMs = now + 180_000,
                    kind = MessageKind.ACTIVITY,
                    detail = "./gradlew test",
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("thinking-chip").assertIsDisplayed()
        compose.onNodeWithText(reasoning, substring = true).assertDoesNotExist()

        // One chip summarises the run and names the newest action. No command text is drawn
        // in the transcript; the timeline only exists inside the sheet.
        compose.onNodeWithText("2 aktivitas", substring = true).assertIsDisplayed()
        compose.onNodeWithText("./gradlew test").assertDoesNotExist()
        compose.onNodeWithText("membaca berkas", substring = true).assertDoesNotExist()

        compose.onNodeWithTag("activity-chip").assertIsDisplayed().performClick()

        compose.onNodeWithTag("activity-sheet").assertIsDisplayed()
        compose.onNodeWithText("Apa yang sedang dilakukan agen").assertIsDisplayed()
        // The timeline is humanised; the raw detail stays on its own monospace line.
        compose.onNodeWithText("Membaca file").assertIsDisplayed()
        compose.onNodeWithText("Menjalankan perintah").assertIsDisplayed()
        compose.onNodeWithText("src/main/App.kt").assertIsDisplayed()
        compose.onNodeWithText("./gradlew test").assertIsDisplayed()

        compose.onNodeWithText("Tutup").performClick()
        compose.onNodeWithTag("activity-sheet").assertDoesNotExist()
        compose.onNodeWithText("membaca berkas", substring = true).assertDoesNotExist()
        compose.onNodeWithText("2 aktivitas", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the activity chip carries the working indicator`() {
        val state = chatState().copy(
            streamingActive = true,
            sending = false,
            messages = listOf(
                ChatMessage("m1", "kerjakan", mine = true, timestampMs = now),
                ChatMessage(
                    "a1",
                    "membaca berkas",
                    mine = false,
                    timestampMs = now + 60_000,
                    kind = MessageKind.ACTIVITY,
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("activity-chip").assertIsDisplayed()
        compose.onNodeWithTag("activity-typing", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `reasoning alone still shows the agent is working`() {
        val reasoning = "Saya perlu memeriksa dua berkas dulu."
        val state = chatState().copy(
            streamingActive = true,
            sending = false,
            messages = listOf(
                ChatMessage("m1", "kerjakan", mine = true, timestampMs = now),
                ChatMessage(
                    "t1",
                    reasoning,
                    mine = false,
                    timestampMs = now + 60_000,
                    kind = MessageKind.THINKING,
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("thinking-chip").assertIsDisplayed()
        compose.onNodeWithText(reasoning, substring = true).assertDoesNotExist()
        compose.onNodeWithTag("header-typing", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `dividers between rows are actually visible in the rendered pixels`() {
        val conversations = (1..3).map { ConversationMeta(id = "c-$it", title = "Judul $it") }
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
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

        val bitmap = renderToBitmap()
        val divider = LightPalette.divider.toArgb()
        var rowsWithLine = 0
        for (y in 0 until bitmap.height) {
            var run = 0
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) == divider) run++ else run = 0
                if (run > bitmap.width / 2) {
                    rowsWithLine++
                    break
                }
            }
        }

        assertTrue("no divider line in the rendered list (rows=$rowsWithLine)", rowsWithLine >= 2)
    }

    @Test
    fun `the active conversation does not get a different background`() {
        val conversations = listOf(
            ConversationMeta(id = "c-1", title = "Percakapan baru"),
            ConversationMeta(id = "c-2", title = "Riset kopi"),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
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

        val bounds = compose.onNodeWithTag("conversation-row-c-1").fetchSemanticsNode().boundsInRoot
        val bitmap = renderToBitmap()
        val pixel = bitmap.getPixel(
            (bounds.left + 2).toInt(),
            (bounds.top + bounds.height / 2).toInt(),
        )
        assertEquals(LightPalette.background.toArgb(), pixel)
    }

    @Test
    fun `tapping a conversation row opens the conversation`() {
        var opened: String? = null
        val conversations = listOf(
            ConversationMeta(id = "c-1", title = "Percakapan baru"),
            ConversationMeta(id = "c-2", title = "Riset kopi"),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
                        activeConversationId = "c-1",
                    ),
                    onOpen = { opened = it },
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = {},
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }

        // The name is the widest part of the row: tapping it must open, not rename.
        compose.onNodeWithText("Riset kopi").performClick()

        assertEquals("c-2", opened)
        compose.onNodeWithText("Ubah judul percakapan").assertDoesNotExist()
    }

    @Test
    fun `long pressing a conversation row offers rename and delete`() {
        var renamed: Pair<String, String>? = null
        val conversations = listOf(ConversationMeta(id = "c-1", title = "Riset kopi"))
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
                        activeConversationId = "c-1",
                    ),
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = {},
                    onRename = { id, title -> renamed = id to title },
                    onOpenSettings = {},
                )
            }
        }

        compose.onNodeWithText("Riset kopi").performTouchInput { longClick() }

        compose.onNodeWithText("Ubah judul percakapan").assertIsDisplayed()
        compose.onNodeWithText("Hapus percakapan").assertIsDisplayed()

        compose.onNodeWithText("Ubah judul percakapan").performClick()
        compose.onNodeWithTag("rename-input").performTextClearance()
        compose.onNodeWithTag("rename-input").performTextInput("Kopi pagi")
        compose.onNodeWithText("Simpan").performClick()

        assertEquals("c-1" to "Kopi pagi", renamed)
    }

    @Test
    fun `batch selection deletes the chosen conversations`() {
        var deleted: Set<String>? = null
        val conversations = listOf(
            ConversationMeta(id = "c-1", title = "Percakapan baru"),
            ConversationMeta(id = "c-2", title = "Riset kopi"),
            ConversationMeta(id = "c-3", title = "Rencana rilis"),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
                        activeConversationId = "c-1",
                    ),
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = { deleted = it },
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }

        // #10: the header has no select-all icon any more; long-press is the way in.
        compose.onNodeWithText("Riset kopi").performTouchInput { longClick() }
        compose.onNodeWithText("Pilih").performClick()
        // The row that opened the sheet is already selected, so the header counts it.
        compose.onNodeWithText("1 dipilih").assertIsDisplayed()
        compose.onNodeWithText("Rencana rilis").performClick()
        compose.onNodeWithText("2 dipilih").assertIsDisplayed()

        compose.onNodeWithText("Hapus").performClick()
        compose.onNodeWithText("Hapus 2 percakapan?").assertIsDisplayed()
        compose.onNodeWithText("Hapus sekarang").performClick()

        assertEquals(setOf("c-2", "c-3"), deleted)
    }

    @Test
    fun `a background refresh does not close the batch delete dialog`() {
        var conversations by mutableStateOf(
            listOf(
                ConversationMeta(id = "c-1", title = "Percakapan baru"),
                ConversationMeta(id = "c-2", title = "Riset kopi"),
                ConversationMeta(id = "c-3", title = "Rencana rilis"),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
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

        compose.onNodeWithText("Riset kopi").performTouchInput { longClick() }
        compose.onNodeWithText("Pilih").performClick()
        compose.onNodeWithText("Rencana rilis").performClick()
        compose.onNodeWithText("Hapus").performClick()
        compose.onNodeWithText("Hapus 2 percakapan?").assertIsDisplayed()

        // A sync can drop a row while the user is confirming; the dialog must keep the
        // snapshot the user selected instead of silently shrinking or disappearing.
        conversations = conversations.filterNot { it.id == "c-3" }
        compose.waitForIdle()

        compose.onNodeWithText("Hapus 2 percakapan?").assertIsDisplayed()
    }

    @Test
    fun `long press offers delete all after a confirmation`() {
        var deleted: Set<String>? = null
        val conversations = listOf(
            ConversationMeta(id = "c-1", title = "Percakapan baru"),
            ConversationMeta(id = "c-2", title = "Riset kopi"),
            ConversationMeta(id = "c-3", title = "Rencana rilis"),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
                        activeConversationId = "c-1",
                    ),
                    onOpen = {},
                    onNew = {},
                    onDelete = {},
                    onDeleteMany = { deleted = it },
                    onRename = { _, _ -> },
                    onOpenSettings = {},
                )
            }
        }

        compose.onNodeWithText("Riset kopi").performTouchInput { longClick() }
        compose.onNodeWithText("Hapus semua percakapan").performClick()
        compose.onNodeWithText("Hapus 3 percakapan?").assertIsDisplayed()
        compose.onNodeWithText("Hapus sekarang").performClick()

        assertEquals(setOf("c-1", "c-2", "c-3"), deleted)
    }

    @Test
    fun `leaving selection mode clears the selection`() {
        val conversations = listOf(
            ConversationMeta(id = "c-1", title = "Percakapan baru"),
            ConversationMeta(id = "c-2", title = "Riset kopi"),
        )
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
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

        compose.onNodeWithText("Riset kopi").performTouchInput { longClick() }
        compose.onNodeWithText("Pilih").performClick()
        compose.onNodeWithText("1 dipilih").assertIsDisplayed()
        compose.onNodeWithContentDescription("Batal pilih").performClick()

        compose.onNodeWithText("Pilih percakapan").assertDoesNotExist()
        compose.onNodeWithText("1 dipilih").assertDoesNotExist()
    }

    @Test
    fun `every conversation row is separated by a divider`() {
        val conversations = (1..3).map { ConversationMeta(id = "c-$it", title = "Judul $it") }
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = conversations,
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

        compose.onAllNodesWithTag("conversation-divider").assertCountEquals(3)
    }

    @Test
    fun `context badge shows usage and opens the details`() {
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = chatState().copy(contextWindow = 1_000_000, perTurnToken = 213_400),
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

        compose.onNodeWithTag("context-badge").assertIsDisplayed()
        compose.onNodeWithText("21%", substring = true).assertExists()

        compose.onNodeWithTag("context-badge").performClick()

        compose.onNodeWithText("Context window").assertExists()
        compose.onNodeWithText("213.4k / 1.0M token").assertExists()
    }

    @Test
    fun `pause and resume call the agent controls`() {
        var paused = 0
        var resumed = 0
        val state = mutableStateOf(chatState(execution = "running"))
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state.value,
                    onSend = {},
                    onDraftChange = {},
                    onResend = {},
                    onOpenSettings = {},
                    onDismissBanner = {},
                    onStartFresh = {},
                    onBack = {},
                    onPauseAgent = { paused++ },
                    onResumeAgent = { resumed++ },
                )
            }
        }

        compose.onNodeWithContentDescription("Jeda agen").performClick()
        assertEquals(1, paused)

        state.value = chatState(execution = "paused")
        compose.onNodeWithContentDescription("Lanjutkan agen").performClick()
        assertEquals(1, resumed)
    }

    @Test
    fun `an image-only message renders an image instead of an empty bubble`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "img-1",
                    text = "",
                    mine = false,
                    timestampMs = now,
                    images = listOf("https://example.com/shot.png"),
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("message-image", useUnmergedTree = true).assertExists()
        // A 64x64 image must keep its intrinsic size, not stretch to the 300dp bubble body.
        val bounds = compose.onNodeWithTag("message-image", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val imageWidth = bounds.right - bounds.left
        assertTrue("image stretched to $imageWidth", imageWidth <= 280.dp)
    }

    @Test
    fun `a malformed image URL shows an unavailable placeholder`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "img-bad",
                    text = "",
                    mine = false,
                    timestampMs = now,
                    images = listOf("https://.../shot.png"),
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("message-image", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Gambar tidak dapat dimuat", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `activity detail stays collapsed until the chip opens the sheet`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "a1",
                    text = "membaca berkas",
                    mine = false,
                    timestampMs = now,
                    kind = MessageKind.ACTIVITY,
                    detail = "terminal · ./gradlew test",
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithText("1 aktivitas · membaca berkas").assertIsDisplayed()
        // No raw command card floats under the chip.
        compose.onNodeWithText("terminal · ./gradlew test").assertDoesNotExist()
        compose.onNodeWithTag("activity-detail").assertDoesNotExist()

        compose.onNodeWithTag("activity-chip").performClick()

        compose.onNodeWithTag("activity-sheet").assertIsDisplayed()
        compose.onNodeWithTag("activity-detail").assertIsDisplayed()
        compose.onNodeWithText("terminal · ./gradlew test").assertIsDisplayed()

        compose.onNodeWithText("Salin aktivitas").performClick()
        assertTrue(
            "the sheet must copy the timeline: ${clipboardText()}",
            clipboardText().contains("./gradlew test"),
        )
    }

    @Test
    fun `task list renders with progress and statuses`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "tasks-1",
                    text = "",
                    mine = false,
                    timestampMs = now,
                    kind = MessageKind.TASKS,
                    tasks = listOf(
                        AgentTask("Riset", AgentTaskStatus.DONE),
                        AgentTask("Rilis", AgentTaskStatus.TODO),
                    ),
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithTag("task-list-card").assertIsDisplayed()
        compose.onNodeWithText("Rencana tugas").assertIsDisplayed()
        compose.onNodeWithText("1/2 selesai").assertIsDisplayed()
        compose.onNodeWithText("Riset").assertIsDisplayed()
        compose.onNodeWithText("Rilis").assertIsDisplayed()
    }

    @Test
    fun `bold and inline code render without markdown markers`() {
        val state = chatState().copy(
            messages = listOf(
                ChatMessage(
                    id = "md-1",
                    text = "**penting** dan `kode`",
                    mine = false,
                    timestampMs = now,
                ),
            ),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state,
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

        compose.onNodeWithText("penting dan kode").assertIsDisplayed()
        compose.onNodeWithText("**penting** dan `kode`").assertDoesNotExist()
    }

    @Test
    fun `the conversation list shows the latest activity`() {
        compose.setContent {
            RollinkTheme {
                ConversationListScreen(
                    state = ChatUiState(
                        phase = Phase.CHAT,
                        screen = Screen.LIST,
                        conversations = listOf(
                            ConversationMeta(
                                id = "c-1",
                                title = "Percakapan",
                                lastActivity = "membaca berkas",
                                lastActivityDetail = "terminal · ./gradlew test",
                                activityCount = 2,
                            ),
                        ),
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

        compose.onNodeWithText("Belum ada pesan").assertExists()
        compose.onNodeWithText("2 aktivitas · membaca berkas").assertDoesNotExist()
    }

    @Test
    fun `streaming does not yank a reader back to the bottom`() {
        val listState = LazyListState()
        val state = mutableStateOf(
            longChat().copy(streamingActive = true, streamingText = "langkah pertama"),
        )
        compose.setContent {
            RollinkTheme {
                ChatScreen(
                    state = state.value,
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
        assertEquals(0, listState.firstVisibleItemIndex)

        state.value = state.value.copy(streamingText = "langkah pertama dan kedua")
        compose.waitForIdle()

        assertEquals("the reader must stay where they scrolled", 0, listState.firstVisibleItemIndex)
    }

    private fun renderToBitmap(): Bitmap {
        compose.waitForIdle()
        val activity = compose.activity
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val view: View = if (content.childCount > 0) content.getChildAt(0) else activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val activity = compose.activity
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        val view: View = if (content.childCount > 0) content.getChildAt(0) else activity.window.decorView
        val root = compose.onRoot().fetchSemanticsNode()
        println(
            "VIEWS decor=${activity.window.decorView.width}x${activity.window.decorView.height} " +
                "content=${view.width}x${view.height} root=${root.size}",
        )
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        assertTrue("render produced a bitmap", bitmap.width > 0 && bitmap.height > 0)
        val file = File("build/reports/screens/$name.png")
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SCREENSHOT ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
