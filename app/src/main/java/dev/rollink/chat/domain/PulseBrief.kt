package dev.rollink.chat.domain

/** What the user wants to see in the conversation list. */
enum class ConversationFilter { ALL, NEEDS_ATTENTION, WORKING }

/**
 * A small, local summary of the list. It never calls the network; every value comes from
 * the conversation metadata that Agent Pulse already fetched.
 */
data class PulseBrief(
    val counts: PulseCounts,
    val needsAttention: List<ConversationMeta>,
    val working: List<ConversationMeta>,
    val oldestWaiting: ConversationMeta?,
) {
    val attentionCount: Int get() = counts.needsYou + counts.error

    val isCalm: Boolean get() = needsAttention.isEmpty() && working.isEmpty()
}

fun pulseBrief(conversations: List<ConversationMeta>): PulseBrief {
    val attention = conversations
        .filter { pulseState(it) == PulseState.NEEDS_YOU || pulseState(it) == PulseState.ERROR }
        .sortedBy(::waitingSince)
    val working = conversations
        .filter { pulseState(it) == PulseState.WORKING }
        .sortedByDescending { it.updatedAt }
    return PulseBrief(
        counts = pulseCounts(conversations),
        needsAttention = attention,
        working = working,
        oldestWaiting = attention.firstOrNull(),
    )
}

fun filterByConversationFilter(
    conversations: List<ConversationMeta>,
    filter: ConversationFilter,
): List<ConversationMeta> = when (filter) {
    ConversationFilter.ALL -> conversations
    ConversationFilter.NEEDS_ATTENTION ->
        conversations
            .filter { pulseState(it) == PulseState.NEEDS_YOU || pulseState(it) == PulseState.ERROR }
            .sortedBy(::waitingSince)
    ConversationFilter.WORKING ->
        conversations
            .filter { pulseState(it) == PulseState.WORKING }
            .sortedByDescending { it.updatedAt }
}

/**
 * The earliest server timestamp that explains how long a row has waited. Unknown timestamps
 * sort last instead of pretending the row is infinitely old.
 */
fun waitingSince(meta: ConversationMeta): Long = listOf(meta.lastReplyAt, meta.updatedAt, meta.lastActivityAt)
    .filter { it > 0 }
    .minOrNull()
    ?: Long.MAX_VALUE
