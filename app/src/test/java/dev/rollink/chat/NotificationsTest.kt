package dev.rollink.chat

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.service.Notifications
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The notification must carry the conversation that produced it, and the tap must be
 * delivered to the running activity instead of starting a second copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationsTest {

    private val context = ApplicationProvider.getApplicationContext<App>()

    @Test
    fun `the reply channel is audible`() {
        val notifications = Notifications(context)
        notifications.ensureChannels()

        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val channel = manager.getNotificationChannel(Notifications.CHANNEL_REPLIES)

        assertNotNull("reply channel must exist", channel)
        assertEquals(
            "the reply must use the same sound as the web client",
            Uri.parse("android.resource://${context.packageName}/${R.raw.web_notification}"),
            channel.sound,
        )
        assertNull("the old silent channel must not linger", manager.getNotificationChannel("replies_v2"))
    }

    @Test
    fun `the reply notification remembers its conversation`() {
        val notifications = Notifications(context)
        val message = ChatMessage("m1", "selesai", mine = false, timestampMs = 1L, state = SendState.SENT)

        notifications.notifyReply(message, "Riset kopi", "c-42")

        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val posted = shadowOf(manager).getNotification(notifications.replyId("c-42"))
        assertNotNull("notification must be posted", posted)
        val intent = shadowOf(posted.contentIntent).savedIntent
        assertEquals("c-42", intent.getStringExtra(Notifications.EXTRA_CONVERSATION_ID))
        assertEquals(MainActivity::class.java.name, intent.component?.className)
    }

    @Test
    fun `replies from two conversations stay in the shade together`() {
        val notifications = Notifications(context)
        val first = ChatMessage("m1", "riset selesai", mine = false, timestampMs = 1L)
        val second = ChatMessage("m2", "draft sudah siap", mine = false, timestampMs = 2L)

        notifications.notifyReply(first, "Riset kopi", "c-42")
        notifications.notifyReply(second, "Draf surat", "c-77")

        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val idA = notifications.replyId("c-42")
        val idB = notifications.replyId("c-77")
        assertTrue("two conversations need two ids", idA != idB)
        assertNotNull("first reply must survive", shadowOf(manager).getNotification(idA))
        assertNotNull("second reply must not overwrite the first", shadowOf(manager).getNotification(idB))

        notifications.clearAll()
        assertNull(shadowOf(manager).getNotification(idA))
        assertNull(shadowOf(manager).getNotification(idB))
    }

    @Test
    fun `pending intents of two conversations do not overwrite each other`() {
        val notifications = Notifications(context)

        val first = notifications.openApp("c-1")
        val second = notifications.openApp("c-2")

        assertTrue(
            "each conversation needs its own request code",
            shadowOf(first).requestCode != shadowOf(second).requestCode,
        )
        assertTrue(
            "the data URI must also keep the intents distinct",
            shadowOf(first).savedIntent.data != shadowOf(second).savedIntent.data,
        )
        assertEquals("c-1", shadowOf(first).savedIntent.getStringExtra(Notifications.EXTRA_CONVERSATION_ID))
        assertEquals("c-2", shadowOf(second).savedIntent.getStringExtra(Notifications.EXTRA_CONVERSATION_ID))
    }

    @Test
    fun `the tap intent is immutable and carries only the conversation id`() {
        val notifications = Notifications(context)

        val pending = notifications.openApp("c-1")

        assertTrue("a mutable pending intent could be hijacked", shadowOf(pending).isImmutable)
        val intent = shadowOf(pending).savedIntent
        assertEquals(
            "the tap must carry nothing but the conversation id",
            setOf(Notifications.EXTRA_CONVERSATION_ID),
            intent.extras?.keySet(),
        )
    }

    @Test
    fun `opening the app removes the reply and monitoring notifications`() {
        val notifications = Notifications(context)
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        notifications.notifyReply(
            ChatMessage("m1", "selesai", mine = false, timestampMs = 1L, state = SendState.SENT),
            "Riset kopi",
            "c-1",
        )
        manager.notify(Notifications.SERVICE_ID, notifications.serviceNotification())
        assertNotNull(
            "reply not posted: ids=" + shadowOf(manager).activeNotifications.joinToString { it.id.toString() } +
                " expected=" + notifications.replyId("c-1"),
            shadowOf(manager).getNotification(notifications.replyId("c-1")),
        )
        assertNotNull(shadowOf(manager).getNotification(Notifications.SERVICE_ID))

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        try {
            assertNull(
                "the reply notification must not survive the app being opened",
                shadowOf(manager).getNotification(notifications.replyId("c-1")),
            )
            assertNull(
                "the monitoring notification must not survive the app being opened",
                shadowOf(manager).getNotification(Notifications.SERVICE_ID),
            )
        } finally {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            controller.destroy()
        }
    }

    @Test
    fun `a tap on a cold start is picked up by the activity`() {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(Notifications.EXTRA_CONVERSATION_ID, "c-7")

        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        try {
            assertEquals("c-7", controller.get().pendingConversation.value)
        } finally {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            controller.destroy()
        }
    }

    @Test
    fun `a tap while the app is open replaces the pending conversation`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        try {
            assertNull(controller.get().pendingConversation.value)

            controller.newIntent(
                Intent(context, MainActivity::class.java)
                    .putExtra(Notifications.EXTRA_CONVERSATION_ID, "c-9"),
            )

            assertEquals("c-9", controller.get().pendingConversation.value)
        } finally {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            controller.destroy()
        }
    }

    @Test
    fun `hidden preview redacts the message and hides it from the lock screen`() {
        val prefs = dev.rollink.chat.data.PrivacyPrefs(context)
        prefs.hideNotificationPreview = true
        try {
            val notifications = Notifications(context)
            val message = ChatMessage("m1", "rahasia proyek", mine = false, timestampMs = 1L, state = SendState.SENT)

            notifications.notifyReply(message, "Riset kopi", "c-42")

            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            val posted = shadowOf(manager).getNotification(notifications.replyId("c-42"))
            assertNotNull(posted)
            assertEquals(
                context.getString(R.string.notif_preview_hidden),
                posted.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString(),
            )
            assertEquals(android.app.Notification.VISIBILITY_SECRET, posted.visibility)
        } finally {
            prefs.hideNotificationPreview = false
        }
    }
}
