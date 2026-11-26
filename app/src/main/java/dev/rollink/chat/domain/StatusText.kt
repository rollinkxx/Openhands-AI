package dev.rollink.chat.domain

/**
 * Exactly one status: the agent's activity. The transport is an implementation detail,
 * so it only replaces the line when nothing can reach the server at all — never appended
 * as a second label ("sedang bekerja · menyambung" told the user two things at once).
 * "offline" therefore needs a failed REST call: a dead socket alone is not evidence, because
 * polling still delivers replies while the socket is down.
 */
fun statusLine(
    streamingActive: Boolean,
    executionStatus: String?,
    sandboxStatus: String?,
    fallback: String,
    connection: Connection,
    loadingHistory: Boolean = false,
    restHealthy: Boolean = true,
): String = if (connection != Connection.LIVE && !restHealthy) {
    // Without a live socket the poll is the only way in, so a failed REST call means nothing
    // reaches the agent — even while the poll loop still labels the transport "polling".
    "offline"
} else {
    statusLabel(streamingActive, executionStatus, sandboxStatus, fallback, loadingHistory)
}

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
): String = when {
    streamingActive -> "sedang menulis…"
    // Working without a single token yet is thinking, not writing.
    executionStatus == "running" -> "berpikir…"
    executionStatus == "waiting_for_confirmation" -> "menunggu konfirmasi"
    executionStatus == "paused" -> "dijeda"
    executionStatus == "stuck" -> "macet"
    executionStatus == "error" -> "ada masalah"
    executionStatus == "deleting" -> "menghapus…"
    sandboxStatus == "PAUSED" -> "sandbox dijeda"
    sandboxStatus == "STARTING" -> "menyiapkan sandbox"
    loadingHistory -> "memuat riwayat…"
    // A running sandbox with nothing to do is simply reachable: "terhubung", never "siap".
    sandboxStatus == "RUNNING" -> "terhubung"
    executionStatus == "finished" -> "terhubung"
    else -> fallback
}
