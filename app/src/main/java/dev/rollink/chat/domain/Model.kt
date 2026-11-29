package dev.rollink.chat.domain

import kotlinx.serialization.Serializable

/**
 * Delivery lifecycle of a message this device originated.
 *
 * PENDING is written to the durable outbox before any network call, so a process death
 * leaves the message recoverable instead of losing it between the tap and the request.
 */
@Serializable
enum class SendState { PENDING, SENDING, SENT, FAILED }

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
    /**
     * Idempotency key for a message this device originated. It is stable across retries and
     * process restarts, so the same tap can never be delivered twice.
     */
    val clientId: String? = null,
    /** Human-readable reason a message is in [SendState.FAILED]; empty otherwise. */
    val failure: String = "",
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
    /** Server execution status, used by the Agent Pulse ring and badge. */
    val executionStatus: String? = null,
    /** Server sandbox status, used to distinguish a paused row from an idle one. */
    val sandboxStatus: String? = null,
    /** Timestamp of the newest agent reply fetched for the list summary. */
    val lastReplyAt: Long = 0,
    /** Legacy local-clock read time; kept for profile compatibility, not for unread decisions. */
    val lastReadAt: Long = 0,
    /** Newest agent reply the user has actually seen; server-clock timestamp. */
    val lastSeenAgentReplyAt: Long = 0,
    /** True when a newer agent reply arrived while this row was not open. */
    val unread: Boolean = false,
    /** Last successful summary fetch from a server timestamp, so unchanged rows are not refetched. */
    val summaryFetchedAt: Long = 0,
    /** Consecutive failed summary fetches; drives exponential backoff. */
    val summaryFailures: Int = 0,
    /** Local-clock time before which this row must not be retried. */
    val nextSummaryAttemptAt: Long = 0,
    /** GitHub (or other provider) repository connected to this conversation, if any. */
    val repoProvider: String? = null,
    val repoFullName: String? = null,
    val repoBranch: String? = null,
    val repoStatus: String? = null,
    /** True once a server conversation list contained this id; absence then means deleted. */
    val serverSeen: Boolean = false,
    /** Pinned rows stay above the recency order and survive a server refresh. */
    val pinned: Boolean = false,
    /** Archived rows are hidden from the default list but kept on disk. */
    val archived: Boolean = false,
) {
    val hasRepository: Boolean get() = !repoFullName.isNullOrBlank()
}

enum class Screen { LIST, CHAT }

enum class RefreshSource { AUTO, MANUAL }

enum class Connection { CONNECTING, LIVE, POLLING, OFFLINE }

enum class Phase { LOADING, AUTH, CHAT }

/** Coarse phase of the agent's current run, enough to render an Agent Run cockpit. */
@Serializable
enum class AgentRunPhase { THINKING, TOOL, WRITING, WAITING, WAITING_USER, PAUSED, DONE, FAILED }

/**
 * Snapshot of the agent's run. The UI can show a phase, the current activity and how long
 * the run has been going without parsing events itself.
 */
@Serializable
data class AgentProgress(
    val phase: AgentRunPhase,
    /** Humanised current activity, e.g. "Menjalankan perintah". */
    val activity: String = "",
    /** Raw tool name behind [activity], when the server supplied one. */
    val tool: String = "",
    val startedAtMs: Long = 0,
    val updatedAtMs: Long = 0,
    /** Elapsed time frozen at the last transition, so it is stable in state. */
    val elapsedMs: Long = 0,
    /** Number of tool activities observed in this run. */
    val steps: Int = 0,
    /** Set only when [phase] is FAILED. */
    val failure: String = "",
) {
    val active: Boolean
        get() = phase != AgentRunPhase.DONE &&
            phase != AgentRunPhase.FAILED &&
            phase != AgentRunPhase.PAUSED
}

/** Humanises tool names and maps server execution statuses onto [AgentRunPhase]. */
object AgentRun {
    private val TOOL_LABELS = mapOf(
        "terminal" to "Menjalankan perintah",
        "bash" to "Menjalankan perintah",
        "file_editor" to "Mengubah berkas",
        "str_replace_editor" to "Mengubah berkas",
        "browser" to "Membuka browser",
        "web_browse" to "Membuka browser",
        "task_tracker" to "Memperbarui rencana",
        "think" to "Berpikir",
        "delegate" to "Mendelegasikan tugas",
    )

    /** A tool with no known label keeps the server's own summary, never an empty string. */
    fun humanizeActivity(tool: String?, label: String): String {
        val fallback = label.trim().ifBlank { "Bekerja" }
        val known = TOOL_LABELS[tool?.trim()?.lowercase()]
        return known ?: fallback
    }

    fun phaseForStatus(status: String?): AgentRunPhase? = when (status?.trim()?.lowercase()) {
        "running", "working", "in_progress", "started" -> AgentRunPhase.THINKING
        "finished", "done", "completed", "idle", "stopped" -> AgentRunPhase.DONE
        "error", "failed", "crashed" -> AgentRunPhase.FAILED
        "paused" -> AgentRunPhase.PAUSED
        "waiting_for_confirmation", "awaiting_user" -> AgentRunPhase.WAITING_USER
        "waiting" -> AgentRunPhase.WAITING
        else -> null
    }

    /**
     * The execution status that matches a phase. A tool event after a stale "error" status
     * must put the header back to "running"; otherwise the header says "ada masalah" while
     * the progress panel shows the agent working.
     */
    fun statusForPhase(phase: AgentRunPhase): String = when (phase) {
        AgentRunPhase.THINKING, AgentRunPhase.TOOL, AgentRunPhase.WRITING -> "running"
        AgentRunPhase.WAITING -> "waiting"
        AgentRunPhase.WAITING_USER -> "waiting_for_confirmation"
        AgentRunPhase.PAUSED -> "paused"
        AgentRunPhase.DONE -> "finished"
        AgentRunPhase.FAILED -> "error"
    }
}

/** Why the server refused a request with a quota or rate-limit error. */
@Serializable
enum class RateLimitKind { RATE_LIMITED, QUOTA_EXCEEDED, UNKNOWN }

/**
 * Typed quota/rate-limit information. [retryAfterMs] and [resetAtMs] are only set when the
 * server actually supplied them; a plain 429 without headers still produces a clear error.
 */
@Serializable
data class RateLimitState(
    val kind: RateLimitKind = RateLimitKind.UNKNOWN,
    val message: String = "",
    val httpCode: Int = 429,
    val retryAfterMs: Long? = null,
    val resetAtMs: Long? = null,
    val remaining: Int? = null,
    val limit: Int? = null,
    val atMs: Long = 0,
)

/** Progress of the file attachments of one outgoing message. */
data class UploadProgress(
    val fileName: String,
    val fileIndex: Int,
    val fileCount: Int,
    val bytesSent: Long = 0,
    val bytesTotal: Long = 0,
    /** True once the user asked to cancel; the upload stops at the next chunk. */
    val cancelling: Boolean = false,
) {
    val fraction: Float get() = if (bytesTotal <= 0) 0f else (bytesSent.toFloat() / bytesTotal).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * PERCENT_SCALE).toInt()
}

private const val PERCENT_SCALE = 100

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
    /** Typed snapshot of the agent's run; null when no run is known yet. */
    val agentProgress: AgentProgress? = null,
    /** Non-null while a file attachment of the current send is uploading. */
    val upload: UploadProgress? = null,
    /** Set when the server refused a request for quota or rate-limit reasons. */
    val rateLimit: RateLimitState? = null,
    /** Outgoing messages still waiting in the durable outbox. */
    val outboxPending: Int = 0,
)
