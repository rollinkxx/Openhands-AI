package dev.rollink.chat.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.ConversationFilter
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.PulseCounts
import dev.rollink.chat.domain.PulseState
import dev.rollink.chat.domain.pulseCounts

private const val PULSE_DOT = "pulse-dot"
private const val PULSE_DOT_ALPHA = "pulse-dot-alpha"

/** The one-line summary above the list: what every agent is doing right now. */
@Composable
internal fun AgentPulseHeader(
    conversations: List<ConversationMeta>,
    lastSyncAt: Long,
    nowMs: Long,
    onOpenBrief: () -> Unit = {},
) {
    if (conversations.isEmpty()) return
    val palette = LocalPalette.current
    val counts = remember(conversations) { pulseCounts(conversations) }
    val subtitle = pulseSubtitle(counts)
    val shape = RoundedCornerShape(18.dp)
    val briefLabel = stringResource(R.string.cd_open_pulse_brief)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(palette.brand, palette.brandDeep)))
            .clickable(role = Role.Button, onClickLabel = briefLabel, onClick = onOpenBrief)
            .semantics { contentDescription = briefLabel }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("agent-pulse-header"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PulseDot(
                color = pulseHeadlineColor(counts),
                active = counts.working > 0,
            )
            BasicText(
                text = stringResource(R.string.pulse_title),
                modifier = Modifier.padding(start = 8.dp),
                style = TextStyle(
                    color = palette.textOnBrand,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (lastSyncAt > 0) {
                BasicText(
                    text = stringResource(
                        R.string.pulse_updated,
                        elapsedLabel(elapsedSince((nowMs - lastSyncAt).coerceAtLeast(0L))),
                    ),
                    style = TextStyle(color = palette.textOnBrand, fontSize = 10.sp),
                )
            }
        }
        BasicText(
            text = subtitle,
            modifier = Modifier.padding(top = 3.dp),
            style = TextStyle(color = palette.textOnBrand, fontSize = 12.sp),
        )
        PulseStatsRow(counts)
        BasicText(
            text = stringResource(R.string.pulse_open_brief),
            modifier = Modifier.padding(top = 8.dp),
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun PulseDot(color: Color, active: Boolean) {
    val alpha = if (active) {
        val transition = rememberInfiniteTransition(label = PULSE_DOT)
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1_100), RepeatMode.Reverse),
            label = PULSE_DOT_ALPHA,
        )
        pulse
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(10.dp)
            .background(color.copy(alpha = alpha), CircleShape)
            .testTag("pulse-live-dot"),
    )
}

@Composable
private fun pulseSubtitle(counts: PulseCounts): String = when {
    counts.needsYou > 0 && counts.working > 0 -> stringResource(
        R.string.pulse_subtitle_needs_you,
        counts.needsYou,
        counts.working,
    )
    counts.needsYou > 0 -> stringResource(R.string.pulse_subtitle_needs_you_only, counts.needsYou)
    counts.error > 0 -> stringResource(R.string.pulse_subtitle_error, counts.error)
    counts.working > 0 -> stringResource(R.string.pulse_subtitle_working, counts.working)
    counts.paused > 0 -> stringResource(R.string.pulse_subtitle_paused, counts.paused)
    else -> stringResource(R.string.pulse_subtitle_calm)
}

@Composable
private fun PulseStatsRow(counts: PulseCounts) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier.padding(top = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (counts.working > 0) {
            PulseStat(
                text = stringResource(R.string.pulse_stat_working, counts.working),
                color = palette.textOnBrand,
                tag = "pulse-stat-working",
            )
        }
        if (counts.needsYou > 0) {
            PulseStat(
                text = stringResource(R.string.pulse_stat_needs_you, counts.needsYou),
                color = palette.warning,
                tag = "pulse-stat-needs-you",
            )
        }
        if (counts.error > 0) {
            PulseStat(
                text = stringResource(R.string.pulse_stat_error, counts.error),
                color = palette.danger,
                tag = "pulse-stat-error",
            )
        }
        if (counts.paused > 0) {
            PulseStat(
                text = stringResource(R.string.pulse_stat_paused, counts.paused),
                color = palette.textOnBrand,
                tag = "pulse-stat-paused",
            )
        }
        if (counts.done > 0) {
            PulseStat(
                text = stringResource(R.string.pulse_stat_done, counts.done),
                color = palette.online,
                tag = "pulse-stat-done",
            )
        }
    }
}

@Composable
private fun PulseStat(text: String, color: Color, tag: String) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        BasicText(
            text = text,
            modifier = Modifier.padding(start = 5.dp),
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
internal fun PulseFilterBar(
    selected: ConversationFilter,
    counts: PulseCounts,
    onSelect: (ConversationFilter) -> Unit,
) {
    val palette = LocalPalette.current
    val attention = counts.needsYou + counts.error
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("pulse-filter-bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseFilterChip(
            label = stringResource(R.string.pulse_filter_all, counts.total),
            selected = selected == ConversationFilter.ALL,
            tag = "pulse-filter-all",
            onClick = { onSelect(ConversationFilter.ALL) },
        )
        PulseFilterChip(
            label = stringResource(R.string.pulse_filter_needs, attention),
            selected = selected == ConversationFilter.NEEDS_ATTENTION,
            tag = "pulse-filter-needs",
            onClick = { onSelect(ConversationFilter.NEEDS_ATTENTION) },
        )
        PulseFilterChip(
            label = stringResource(R.string.pulse_filter_working, counts.working),
            selected = selected == ConversationFilter.WORKING,
            tag = "pulse-filter-working",
            onClick = { onSelect(ConversationFilter.WORKING) },
        )
    }
}

@Composable
private fun PulseFilterChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) palette.brand else palette.composer)
            .border(1.dp, if (selected) palette.brand else palette.divider, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .padding(horizontal = 14.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) palette.textOnBrand else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
internal fun pulseRingColor(state: PulseState): Color? {
    val palette = LocalPalette.current
    return when (state) {
        PulseState.WORKING -> palette.brand
        PulseState.NEEDS_YOU -> palette.warning
        PulseState.DONE -> palette.online
        PulseState.PAUSED -> palette.textSecondary
        PulseState.ERROR -> palette.danger
        PulseState.IDLE -> null
    }
}

@Composable
internal fun PulseBadge(state: PulseState, modifier: Modifier = Modifier) {
    val res = pulseBadgeRes(state) ?: return
    val color = pulseRingColor(state) ?: return
    val palette = LocalPalette.current
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("pulse-badge-${state.name.lowercase()}"),
    ) {
        BasicText(
            text = stringResource(res),
            style = TextStyle(
                color = if (state == PulseState.PAUSED) palette.textPrimary else color,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
internal fun PulseSectionHeader(text: String, tag: String) {
    val palette = LocalPalette.current
    BasicText(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            .testTag(tag),
        style = TextStyle(
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

@Composable
private fun pulseHeadlineColor(counts: PulseCounts): Color {
    val palette = LocalPalette.current
    return when {
        counts.needsYou > 0 -> palette.warning
        counts.error > 0 -> palette.danger
        counts.working > 0 -> palette.textOnBrand
        counts.done > 0 -> palette.online
        else -> palette.textOnBrand.copy(alpha = 0.8f)
    }
}

private fun pulseBadgeRes(state: PulseState): Int? = when (state) {
    PulseState.WORKING -> R.string.pulse_badge_working
    PulseState.NEEDS_YOU -> R.string.pulse_badge_needs_you
    PulseState.DONE -> R.string.pulse_badge_done
    PulseState.PAUSED -> R.string.pulse_badge_paused
    PulseState.ERROR -> R.string.pulse_badge_error
    PulseState.IDLE -> null
}

@Composable
internal fun pulseAccessibilityLabel(state: PulseState): String =
    stringResource(R.string.cd_pulse_status, stringResource(pulseStateLabelRes(state)))

fun pulseStateLabelRes(state: PulseState): Int = when (state) {
    PulseState.WORKING -> R.string.pulse_badge_working
    PulseState.NEEDS_YOU -> R.string.pulse_badge_needs_you
    PulseState.DONE -> R.string.pulse_badge_done
    PulseState.PAUSED -> R.string.pulse_badge_paused
    PulseState.ERROR -> R.string.pulse_badge_error
    PulseState.IDLE -> R.string.pulse_state_idle
}
