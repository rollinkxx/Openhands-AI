package dev.rollink.chat.domain

import kotlinx.serialization.Serializable

@Serializable
enum class SendState { SENDING, SENT, FAILED }

@Serializable
enum class MessageKind { TEXT, ACTIVITY, SYSTEM, THINKING, TASKS }

@Serializable
enum class AgentTaskStatus { TODO, IN_PROGRESS, DONE }

/** One item from the agent's task_tracker plan. */
@Serializable
data class AgentTask(
    val title: String,
    val status: AgentTaskStatus = AgentTaskStatus.TODO,
    val notes: String = "",
)

/** A file chosen in the composer, held in memory only until the send completes. */
data class OutgoingAttachment(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray,
    val isImage: Boolean,
) {
    val size: Int get() = bytes.size
}

@Serializable
data class ChatMessage(
    val id: String,
    val text: String,
    val mine: Boolean,
    val timestampMs: Long,
    val kind: MessageKind = MessageKind.TEXT,
    val state: SendState = SendState.SENT,
    val activityCount: Int = 1,
    /** Bounded, redacted snippet for an activity row; empty for chat messages. */
    val detail: String = "",
    /** Image URLs attached to this message; data: and http(s) URLs are both valid. */
    val images: List<String> = emptyList(),
    /** Snapshot of the agent's task_tracker plan; only used by MessageKind.TASKS. */
    val tasks: List<AgentTask> = emptyList(),
)

/** One OpenHands conversation; its memory is isolated from every other conversation. */
@Serializable
data class ConversationMeta(
    val id: String,
    val title: String = "Percakapan baru",
    val preview: String = "",
    val updatedAt: Long = 0,
    /** Sync cursor for this conversation only. */
    val lastEventTs: Long = 0,
    /** Set when the user renamed it: the server title must never overwrite this. */
    val customTitle: String? = null,
    /** Unsent composer text, kept so leaving the screen does not throw away typing. */
    val draft: String = "",
    /** Last tool activity, shown in the conversation list like the transcript chip. */
    val lastActivity: String = "",
    /** Bounded, redacted snippet of the latest activity, shown under the list chip. */
    val lastActivityDetail: String = "",
    val lastActivityAt: Long = 0,
    /** Size of the latest activity run, matching the transcript chip. */
    val activityCount: Int = 0,
    /** True once a server conversation list contained this id; absence then means deleted. */
    val serverSeen: Boolean = false,
)

enum class Screen { LIST, CHAT }

enum class RefreshSource { AUTO, MANUAL }

enum class Connection { CONNECTING, LIVE, POLLING, OFFLINE }

enum class Phase { LOADING, AUTH, CHAT }

data class ChatUiState(
    val phase: Phase = Phase.LOADING,
    val messages: List<ChatMessage> = emptyList(),
    val streamingText: String = "",
    val streamingActive: Boolean = false,
    val connection: Connection = Connection.OFFLINE,
    val subtitle: String = "agen otonom",
    val sending: Boolean = false,
    val banner: String? = null,
    val error: String? = null,
    val backgroundEnabled: Boolean = true,
    val conversationId: String? = null,
    /** Agent-server base URL and key used to fetch inline images from the conversation host. */
    val imageBaseUrl: String = "",
    val imageSessionKey: String = "",
    val sandboxStatus: String? = null,
    val executionStatus: String? = null,
    /** Context-window size reported by the agent server; 0 means unknown. */
    val contextWindow: Int = 0,
    /** Tokens currently held in the agent's context. */
    val perTurnToken: Int = 0,
    /** True while a pause/resume request is in flight. */
    val agentActionBusy: Boolean = false,
    val conversations: List<ConversationMeta> = emptyList(),
    val activeConversationId: String? = null,
    /** Composer text of the active conversation. */
    val draft: String = "",
    /**
     * False only after the REST API itself failed. The realtime socket dropping is not proof
     * that the agent is unreachable, so it must never be reported as "offline".
     */
    val restHealthy: Boolean = true,
    val screen: Screen = Screen.CHAT,
    val creating: Boolean = false,
    /** True while the first history page for the opened conversation is being fetched. */
    val loadingHistory: Boolean = false,
    /** Platform-wide memory: written by the agent, injected into new conversations. */
    val memoryEnabled: Boolean = false,
    val memoryContext: String = "",
    val memoryBusy: Boolean = false,
    val authError: String? = null,
    val authBusy: Boolean = false,
    val signedInAs: String? = null,
    /** The server no longer has the active conversation; offer a fresh one instead of a hint. */
    val conversationGone: Boolean = false,
    /** True while the local store holds older messages the screen is not showing yet. */
    val moreHistoryAvailable: Boolean = false,
    /** True while the conversation list is being refreshed from the server. */
    val listRefreshing: Boolean = false,
    /** Why the list is refreshing; auto refreshes stay visually silent. */
    val listRefreshSource: RefreshSource? = null,
    /** Wall-clock time of the last successful conversation-list refresh. */
    val lastSyncAt: Long = 0,
    /** Refresh failure shown on the list without hiding a chat banner. */
    val listSyncError: String? = null,
)
