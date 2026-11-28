package dev.rollink.chat.domain

import kotlin.math.abs

/**
 * Decides whether an optimistic bubble is the server's copy of the same message.
 *
 * Text alone is not enough: the user can send "ok" while an earlier agent message also says
 * "ok", and dropping the bubble then hides a message that really was delivered. A real echo
 * carries the same text and a server timestamp from the same round trip.
 */
object EchoRules {

    /** How far apart a user's own server copy can be, allowing for clock skew between sides. */
    const val WINDOW_MS: Long = 10 * 60 * 1000L

    /**
     * A copy the server labelled as agent is only believable as our echo when it lands at
     * almost the same instant; a longer gap means the agent really said the same words.
     */
    const val AGENT_COPY_WINDOW_MS: Long = 60 * 1000L

    const val LOCAL_PREFIX = "local-"

    fun isLocal(message: ChatMessage): Boolean = message.id.startsWith(LOCAL_PREFIX)

    fun isEchoedLocally(
        local: ChatMessage,
        serverMessages: List<ChatMessage>,
        windowMs: Long = WINDOW_MS,
        agentWindowMs: Long = AGENT_COPY_WINDOW_MS,
    ): Boolean {
        if (!isLocal(local) || local.state != SendState.SENT) return false
        val text = local.text.trim()
        if (text.isEmpty()) return false
        return serverMessages.any { server ->
            !isLocal(server) &&
                server.text.trim() == text &&
                abs(server.timestampMs - local.timestampMs) <=
                (if (server.mine) windowMs else agentWindowMs)
        }
    }

    /**
     * Every local row that the server already echoed back, so callers can remove them.
     * Server rows are indexed by text once; scanning the whole transcript for every local
     * row made this quadratic on a 1.500-message screen.
     */
    fun staleLocalCopies(
        messages: List<ChatMessage>,
        windowMs: Long = WINDOW_MS,
        agentWindowMs: Long = AGENT_COPY_WINDOW_MS,
    ): List<ChatMessage> {
        val serverByText = messages
            .asSequence()
            .filterNot(::isLocal)
            .groupBy { it.text.trim() }
        return messages.filter { local ->
            if (!isLocal(local) || local.state != SendState.SENT) return@filter false
            val text = local.text.trim()
            if (text.isEmpty()) return@filter false
            serverByText[text]?.any { server ->
                abs(server.timestampMs - local.timestampMs) <=
                    (if (server.mine) windowMs else agentWindowMs)
            } == true
        }
    }
}
