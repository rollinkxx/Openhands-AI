package dev.rollink.chat.ui.components

import dev.rollink.chat.domain.Connection

/** Everything the chat header renders; callbacks stay on [ChatTopBar]. */
data class ChatHeaderState(
    val title: String,
    val subtitle: String,
    val conversationId: String,
    val contextWindow: Int,
    val perTurnToken: Int,
    val agentRunning: Boolean,
    val agentPaused: Boolean,
    val agentActionBusy: Boolean,
    val showTyping: Boolean,
    val connection: Connection = Connection.OFFLINE,
    val restHealthy: Boolean = true,
    val repoProvider: String? = null,
    val repoFullName: String? = null,
    val repoBranch: String? = null,
)
