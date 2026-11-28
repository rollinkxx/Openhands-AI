package dev.rollink.chat.domain

/**
 * Exactly one status: the agent's activity, or the transport when the transport is the
 * limiting fact. A live socket keeps the agent status even if a REST call failed, because
 * replies still arrive. Without a live socket, a failed REST call means nothing reaches the
 * server, so "offline" wins over any agent label.
 */
fun statusLine(
    streamingActive: Boolean,
    executionStatus: String?,
    sandboxStatus: String?,
    fallback: String,
    connection: Connection,
    loadingHistory: Boolean = false,
    restHealthy: Boolean = true,
): String = when {
    connection == Connection.LIVE -> statusLabel(
        streamingActive,
        executionStatus,
        sandboxStatus,
        fallback,
        loadingHistory,
    )
    !restHealthy -> "offline"
    connection == Connection.CONNECTING -> "menyambung…"
    // Polling still delivers, so the agent status stays; the header dot names the transport.
    connection == Connection.POLLING -> statusLabel(
        streamingActive,
        executionStatus,
        sandboxStatus,
        fallback,
        loadingHistory,
    )
    connection == Connection.OFFLINE -> "tanpa realtime"
    else -> statusLabel(streamingActive, executionStatus, sandboxStatus, fallback, loadingHistory)
}

private val EXECUTION_LABELS = mapOf(
    // Working without a single token yet is thinking, not writing.
    "running" to "berpikir…",
    "queued" to "menunggu agen",
    "waiting" to "menunggu agen",
    "waiting_for_confirmation" to "menunggu konfirmasi",
    "awaiting_user" to "menunggu konfirmasi",
    "paused" to "dijeda",
    "stuck" to "macet",
    "error" to "ada masalah",
    "deleting" to "menghapus…",
    "finished" to "terhubung",
)

/**
 * Header subtitle. The server reports two independent facts — sandbox lifecycle
 * (RUNNING/PAUSED/STARTING) and execution status (idle/running/finished) — and the
 * run state is what the user cares about, so it wins over the sandbox text.
 */
fun statusLabel(
    streamingActive: Boolean,
    executionStatus: String?,
    sandboxStatus: String?,
    fallback: String,
    loadingHistory: Boolean = false,
): String {
    if (streamingActive) return "sedang menulis…"
    EXECUTION_LABELS[executionStatus]?.let { return it }
    return when {
        sandboxStatus == "PAUSED" -> "sandbox dijeda"
        sandboxStatus == "STARTING" -> "menyiapkan sandbox"
        loadingHistory -> "memuat riwayat…"
        // A running sandbox with nothing to do is simply reachable: "terhubung", never "siap".
        sandboxStatus == "RUNNING" -> "terhubung"
        else -> fallback
    }
}
