package dev.rollink.chat

import android.content.Intent
import android.text.SpannedString
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The ACTION_SEND text/plain target: parsing, sanitising, and the manifest registration. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareTargetTest {

    private fun send(text: String?, type: String = "text/plain") = Intent(Intent.ACTION_SEND).apply {
        this.type = type
        if (text != null) putExtra(Intent.EXTRA_TEXT, text)
    }

    @Test
    fun `a plain shared text is accepted and trimmed`() {
        assertEquals("halo", sharedTextFrom(send("  halo  ")))
    }

    @Test
    fun `blank or missing text is ignored`() {
        assertNull(sharedTextFrom(send(null)))
        assertNull(sharedTextFrom(send("   \n ")))
        assertNull(sharedTextFrom(null))
    }

    @Test
    fun `only ACTION_SEND text is accepted`() {
        val view = Intent(Intent.ACTION_VIEW).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "bukan share")
        }
        assertNull(sharedTextFrom(view))
        assertNull(sharedTextFrom(send("gambar", type = "image/png")))
    }

    @Test
    fun `a malformed extra does not crash`() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, 42)
        }
        assertNull(sharedTextFrom(intent))
    }

    @Test
    fun `a char sequence extra is accepted`() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, SpannedString("teks kaya"))
        }
        assertEquals("teks kaya", sharedTextFrom(intent))
    }

    @Test
    fun `long text is capped`() {
        val shared = sharedTextFrom(send("a".repeat(MAX_SHARED_TEXT + 500)))
        assertEquals(MAX_SHARED_TEXT, shared?.length)
    }

    @Test
    fun `an existing draft is kept and the share is appended`() {
        assertEquals("draf saya\n\nteks dibagikan", draftWithSharedText("draf saya", "teks dibagikan"))
        assertEquals("teks dibagikan", draftWithSharedText("   ", "teks dibagikan"))
    }

    @Test
    fun `the manifest registers MainActivity as a text share target`() {
        val context = ApplicationProvider.getApplicationContext<App>()
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .addCategory(Intent.CATEGORY_DEFAULT)
        val resolved = context.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.name }

        assertTrue(
            "MainActivity must appear in the share sheet: $resolved",
            MainActivity::class.java.name in resolved,
        )
    }

    @Test
    fun `a recreated activity does not read the share again`() {
        // Rotation keeps the original ACTION_SEND intent, and the draft already has its text.
        assertNull(sharedTextForCreate(send("halo"), hasSavedState = true))
    }

    @Test
    fun `a fresh create reads the share`() {
        assertEquals("halo", sharedTextForCreate(send("  halo  "), hasSavedState = false))
        assertNull(sharedTextForCreate(null, hasSavedState = false))
    }

    @Test
    fun `a notification intent is not mistaken for a share`() {
        val notification = Intent(Intent.ACTION_MAIN).apply {
            putExtra("dev.rollink.chat.EXTRA_CONVERSATION_ID", "c-1")
        }
        assertNull(sharedTextFrom(notification))
    }

    @Test
    fun `a share waits for a signed-in session`() {
        assertEquals(
            ShareAction.Wait,
            shareAction("teks", Phase.AUTH, Screen.LIST, "c-1", loadingHistory = false, draft = ""),
        )
    }

    @Test
    fun `a share waits while the conversation is still loading`() {
        assertEquals(
            ShareAction.Wait,
            shareAction("teks", Phase.CHAT, Screen.CHAT, "c-1", loadingHistory = true, draft = ""),
        )
    }

    @Test
    fun `a share without an active conversation waits`() {
        assertEquals(
            ShareAction.Wait,
            shareAction("teks", Phase.CHAT, Screen.CHAT, null, loadingHistory = false, draft = ""),
        )
    }

    @Test
    fun `a share opens the conversation from the list`() {
        assertEquals(
            ShareAction.Open("c-1"),
            shareAction("teks", Phase.CHAT, Screen.LIST, "c-1", loadingHistory = false, draft = ""),
        )
    }

    @Test
    fun `a share becomes a draft and keeps the existing draft`() {
        assertEquals(
            ShareAction.Apply("draf lama\n\nteks"),
            shareAction("teks", Phase.CHAT, Screen.CHAT, "c-1", loadingHistory = false, draft = "draf lama"),
        )
    }

    @Test
    fun `an empty share is a no-op`() {
        assertEquals(
            ShareAction.Wait,
            shareAction(null, Phase.CHAT, Screen.CHAT, "c-1", loadingHistory = false, draft = ""),
        )
    }
}
