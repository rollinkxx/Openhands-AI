package dev.rollink.chat.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.rollink.chat.R
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.PulseState
import dev.rollink.chat.domain.pulseState

/** After this long without a tool event the row says "last active", not "still working". */
internal const val ACTIVE_STALE_MS = 2 * 60 * 1000L

private const val MINUTE_MS = 60 * 1000L
private const val HOUR_MS = 60 * MINUTE_MS

/** Coarse on purpose: a row only needs to say "a while ago", not a stopwatch. */
internal sealed interface Elapsed {
    data object JustNow : Elapsed

    data class Minutes(val minutes: Long) : Elapsed

    data class Hours(val hours: Long) : Elapsed
}

internal fun elapsedSince(elapsedMs: Long): Elapsed = when {
    elapsedMs < MINUTE_MS -> Elapsed.JustNow
    elapsedMs < HOUR_MS -> Elapsed.Minutes(elapsedMs / MINUTE_MS)
    else -> Elapsed.Hours(elapsedMs / HOUR_MS)
}

/**
 * What a list row should say under the title.
 *
 * Priority: a final message beats a live status, and a live status beats the stale preview.
 * `updatedAt` is the newest message of any kind and `lastActivityAt` the newest tool call, so
 * the agent is still working exactly while the newest event is a tool call.
 */
internal sealed interface ListPreview {
    data class Final(val text: String) : ListPreview

    data class Active(
        val kind: ActivityKind,
        val raw: String,
        val elapsed: Elapsed,
        val stale: Boolean,
    ) : ListPreview

    /** The agent is working but the row has no tool label to show. */
    data object Waiting : ListPreview
}

internal fun listPreview(meta: ConversationMeta, nowMs: Long): ListPreview {
    val working = pulseState(meta) == PulseState.WORKING ||
        (meta.lastActivityAt > 0 && meta.lastActivityAt >= meta.updatedAt)
    if (!working) return ListPreview.Final(meta.preview)
    if (meta.lastActivity.isBlank() || meta.lastActivityAt <= 0) return ListPreview.Waiting
    val elapsedMs = (nowMs - meta.lastActivityAt).coerceAtLeast(0L)
    return ListPreview.Active(
        kind = activityKind(meta.lastActivity),
        raw = meta.lastActivity,
        elapsed = elapsedSince(elapsedMs),
        stale = elapsedMs > ACTIVE_STALE_MS,
    )
}

@Composable
internal fun elapsedLabel(elapsed: Elapsed): String = when (elapsed) {
    Elapsed.JustNow -> stringResource(R.string.list_status_just_now)
    is Elapsed.Minutes -> stringResource(R.string.list_status_minutes, elapsed.minutes)
    is Elapsed.Hours -> stringResource(R.string.list_status_hours, elapsed.hours)
}
