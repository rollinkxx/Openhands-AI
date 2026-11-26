package dev.rollink.chat.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.rollink.chat.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process alive so the WebSocket stays connected while the app is closed,
 * which is what makes replies arrive in about a second. The persistent notification
 * is deliberately silent and can be swiped away.
 */
class ChatService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collecting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as App
        app.container.notifications.ensureChannels()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            Notifications.SERVICE_ID,
            app.container.notifications.serviceNotification(),
            type,
        )

        app.container.repo.start()
        if (!app.container.repo.isSignedIn()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!collecting) {
            collecting = true
            scope.launch {
                app.container.repo.agentReplies.collect { message ->
                    if (app.isForeground) {
                        app.container.notifications.cancelReply()
                    } else {
                        app.container.notifications.notifyReply(
                            message = message,
                            title = app.container.repo.activeTitle(),
                            conversationId = app.container.repo.state.value.activeConversationId,
                        )
                    }
                }
            }
            scope.launch {
                app.container.repo.state.collect { state ->
                    if (state.phase == dev.rollink.chat.domain.Phase.AUTH) stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Returns false when the platform refused to start the foreground service. */
        fun start(context: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, ChatService::class.java))
            true
        }.getOrDefault(false)

        fun stop(context: Context) {
            context.stopService(Intent(context, ChatService::class.java))
        }
    }
}
