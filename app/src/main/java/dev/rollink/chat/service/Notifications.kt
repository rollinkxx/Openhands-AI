package dev.rollink.chat.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import dev.rollink.chat.MainActivity
import dev.rollink.chat.R
import dev.rollink.chat.data.PrivacyPrefs
import dev.rollink.chat.domain.ChatMessage

class Notifications(private val context: Context) {

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)

        val service = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notif_channel_service),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = context.getString(R.string.notif_channel_service_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val replies = NotificationChannel(
            CHANNEL_REPLIES,
            context.getString(R.string.notif_channel_replies),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_replies_desc)
            // Match the web client's notification.mp3 instead of the device default.
            setSound(
                webNotificationSound(),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
        }

        manager.createNotificationChannel(service)
        manager.createNotificationChannel(replies)
        // Android freezes a channel's sound after creation; drop the older silent ids.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_REPLIES)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_REPLIES_V2)
    }

    private fun webNotificationSound(): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.web_notification}")

    fun serviceNotification(): Notification = NotificationCompat.Builder(context, CHANNEL_SERVICE)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(R.string.notif_service_active))
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setSilent(true)
        .setShowWhen(false)
        .setOngoing(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(openApp(null))
        .build()

    fun replyNotification(message: ChatMessage, title: String, conversationId: String?): Notification {
        val hidePreview = PrivacyPrefs(context).hideNotificationPreview
        val preview = if (hidePreview) {
            context.getString(R.string.notif_preview_hidden)
        } else {
            message.text.replace('\n', ' ').take(240)
        }
        return NotificationCompat.Builder(context, CHANNEL_REPLIES)
            .setSmallIcon(R.drawable.ic_notification)
            // A tapped reply is read: the notification must not stay in the status bar.
            .setAutoCancel(true)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(
                if (hidePreview) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE,
            )
            .setContentIntent(openApp(conversationId))
            .build()
    }

    /**
     * One notification per conversation: a single shared id made the second reply overwrite
     * the first, so a message from another chat vanished from the shade.
     */
    fun notifyReply(message: ChatMessage, title: String, conversationId: String?) {
        val id = replyId(conversationId)
        postedReplies += id
        context.getSystemService(NotificationManager::class.java)
            .notify(id, replyNotification(message, title, conversationId))
    }

    /** Called when the app is back in front: the reply is visible in the chat now. */
    /** Notification id for a conversation: one shade entry per chat instead of one shared. */
    fun replyId(conversationId: String?): Int = REPLY_ID + (conversationId?.hashCode() ?: 0).and(0x0FFFFFFF)

    fun cancelReply() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(REPLY_ID)
        synchronized(postedReplies) { postedReplies.toList() }.forEach(manager::cancel)
        postedReplies.clear()
    }

    /**
     * Clears both notifications. The monitoring notification survives a killed process, so
     * opening the app has to remove it explicitly instead of trusting the service teardown.
     */
    fun clearAll() {
        context.getSystemService(NotificationManager::class.java).apply {
            cancel(REPLY_ID)
            synchronized(postedReplies) { postedReplies.toList() }.forEach(::cancel)
            postedReplies.clear()
            cancel(SERVICE_ID)
        }
    }

    /**
     * Tapping the notification must land in the conversation that produced it. The id
     * travels as an extra, and each conversation gets its own request code so a newer
     * notification cannot overwrite the pending intent of another one.
     */
    fun openApp(conversationId: String?): PendingIntent {
        val identity = conversationId ?: "none"
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            // PendingIntent identity includes the data URI, so two ids with the same hash
            // still get separate intents instead of one overwriting the other.
            .setData(Uri.parse("rollink://conversation/${Uri.encode(identity)}"))
        if (conversationId != null) intent.putExtra(EXTRA_CONVERSATION_ID, conversationId)
        return PendingIntent.getActivity(
            context,
            conversationId?.hashCode() ?: 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        /**
         * Reply notification ids already posted. Process-wide on purpose: the activity owns a
         * different Notifications instance than the service, and "clear all" on resume must
         * still find what the service posted.
         */
        private val postedReplies = java.util.Collections.synchronizedSet(mutableSetOf<Int>())

        const val EXTRA_CONVERSATION_ID = "dev.rollink.chat.CONVERSATION_ID"
        const val CHANNEL_SERVICE = "service"

        // Android 8+ freezes a channel's sound after creation. Each sound change needs a new
        // id; the old ids are deleted in ensureChannels so Settings shows one reply channel.
        const val CHANNEL_REPLIES = "replies_v3"
        private const val LEGACY_CHANNEL_REPLIES = "replies"
        private const val LEGACY_CHANNEL_REPLIES_V2 = "replies_v2"
        const val SERVICE_ID = 1001
        const val REPLY_ID = 2001
    }
}
