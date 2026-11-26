package dev.rollink.chat.ui.components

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
)
