package dev.rollink.chat.domain

/** Coarse state of one conversation row in the Agent Pulse list. */
enum class PulseState { WORKING, NEEDS_YOU, DONE, PAUSED, ERROR, IDLE }

/** Counts shown in the Agent Pulse header. */
data class PulseCounts(
    val working: Int = 0,
    val needsYou: Int = 0,
    val done: Int = 0,
    val paused: Int = 0,
    val error: Int = 0,
) {
    val total: Int get() = working + needsYou + done + paused + error
}

private val WORKING_STATUSES = setOf("running", "working", "in_progress", "started", "queued", "starting")
private val NEEDS_YOU_STATUSES = setOf("waiting_for_confirmation", "awaiting_user", "waiting", "stuck")
private val DONE_STATUSES = setOf("finished", "done", "completed", "stopped")
private val ERROR_STATUSES = setOf("error", "failed", "crashed")

/**
 * Maps the server's execution/sandbox status onto the one state a row can show.
 * User-action and failure states win over a paused sandbox: a paused row that is
 * actually waiting for confirmation or has failed must not disappear from "Perlu Anda"
 * or hide its error. Paused only outranks stale working/done status.
 */
fun pulseState(meta: ConversationMeta): PulseState {
    val execution = meta.executionStatus?.trim()?.lowercase()
    val sandbox = meta.sandboxStatus?.trim()?.lowercase()
    return when {
        execution in NEEDS_YOU_STATUSES -> PulseState.NEEDS_YOU
        execution in ERROR_STATUSES || sandbox == "error" -> PulseState.ERROR
        sandbox == "paused" -> PulseState.PAUSED
        execution in WORKING_STATUSES || sandbox == "starting" -> PulseState.WORKING
        execution in DONE_STATUSES -> PulseState.DONE
        else -> PulseState.IDLE
    }
}

fun pulseCounts(conversations: List<ConversationMeta>): PulseCounts {
    var working = 0
    var needsYou = 0
    var done = 0
    var paused = 0
    var error = 0
    conversations.forEach { meta ->
        when (pulseState(meta)) {
            PulseState.WORKING -> working++
            PulseState.NEEDS_YOU -> needsYou++
            PulseState.DONE -> done++
            PulseState.PAUSED -> paused++
            PulseState.ERROR -> error++
            PulseState.IDLE -> Unit
        }
    }
    return PulseCounts(working, needsYou, done, paused, error)
}
