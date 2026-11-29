package dev.rollink.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.rollink.chat.domain.ConversationFilter
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.pulseBrief
import dev.rollink.chat.ui.PulseBriefSheet
import dev.rollink.chat.ui.RollinkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class PulseBriefSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_764_000_000_000L

    private fun meta(
        id: String,
        execution: String? = null,
        preview: String = "",
        updatedAt: Long = 0,
        lastReplyAt: Long = 0,
    ) = ConversationMeta(
        id = id,
        title = id,
        preview = preview,
        executionStatus = execution,
        updatedAt = updatedAt,
        lastReplyAt = lastReplyAt,
    )

    private fun show(
        metas: List<ConversationMeta>,
        onOpen: (String) -> Unit = {},
        onFilter: (ConversationFilter) -> Unit = {},
    ) {
        compose.setContent {
            RollinkTheme {
                PulseBriefSheet(
                    brief = pulseBrief(metas),
                    lastSyncAt = now - 30_000,
                    nowMs = now,
                    onOpen = onOpen,
                    onFilter = onFilter,
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun `the brief names the waiting decisions and the oldest one`() {
        show(
            listOf(
                meta("waiting", "waiting_for_confirmation", "Setujui langkah ini", lastReplyAt = now - 120_000),
                meta("error", "failed", "Gagal menjalankan tes", updatedAt = now - 60_000),
                meta("working", "running", "Mengerjakan tes"),
            ),
        )

        compose.onNodeWithTag("pulse-brief-sheet").assertIsDisplayed()
        compose.onNodeWithText("2 keputusan menunggu").assertIsDisplayed()
        compose.onNodeWithTag("pulse-brief-oldest").assertIsDisplayed()
        compose.onNodeWithTag("pulse-brief-row-waiting").assertIsDisplayed()
        compose.onNodeWithTag("pulse-brief-row-error").assertIsDisplayed()
        compose.onNodeWithTag("pulse-brief-row-working").assertIsDisplayed()
    }

    @Test
    fun `a brief row opens the conversation`() {
        var opened: String? = null
        show(
            listOf(meta("waiting", "waiting_for_confirmation", lastReplyAt = now - 120_000)),
            onOpen = { opened = it },
        )

        compose.onNodeWithTag("pulse-brief-row-waiting").performClick()

        assertEquals("waiting", opened)
    }

    @Test
    fun `the filter action asks for needs attention`() {
        var filter: ConversationFilter? = null
        show(
            listOf(meta("waiting", "waiting_for_confirmation", lastReplyAt = now - 120_000)),
            onFilter = { filter = it },
        )

        compose.onNodeWithTag("pulse-brief-filter").performClick()

        assertEquals(ConversationFilter.NEEDS_ATTENTION, filter)
    }

    @Test
    fun `an empty brief is calm`() {
        show(emptyList())

        compose.onNodeWithText("Semua tenang").assertIsDisplayed()
        compose.onNodeWithTag("pulse-brief-filter").assertDoesNotExist()
    }
}
