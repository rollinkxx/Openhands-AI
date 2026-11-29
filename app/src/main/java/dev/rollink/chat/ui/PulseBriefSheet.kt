package dev.rollink.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.ConversationFilter
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.PulseBrief
import dev.rollink.chat.domain.pulseState
import dev.rollink.chat.domain.waitingSince
import dev.rollink.chat.ui.components.TextAction

/**
 * The actionable version of Agent Pulse: what waits, which one waited longest, and what is
 * still running. Every row opens the conversation; the footer turns the list into focus mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PulseBriefSheet(
    brief: PulseBrief,
    lastSyncAt: Long,
    nowMs: Long,
    onOpen: (String) -> Unit,
    onFilter: (ConversationFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.background,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BriefDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("pulse-brief-sheet"),
        ) {
            BriefHeader(lastSyncAt = lastSyncAt, nowMs = nowMs, onDismiss = onDismiss)
            BriefHero(brief = brief)
            brief.oldestWaiting?.let { meta ->
                BriefOldest(meta = meta, nowMs = nowMs, onOpen = onOpen)
            }
            if (brief.needsAttention.isNotEmpty()) {
                BriefSectionHeader(stringResource(R.string.brief_section_attention))
                brief.needsAttention.take(5).forEach { meta ->
                    BriefRow(meta = meta, nowMs = nowMs, onOpen = onOpen)
                }
            }
            if (brief.working.isNotEmpty()) {
                BriefSectionHeader(stringResource(R.string.brief_section_working))
                brief.working.take(3).forEach { meta ->
                    BriefRow(meta = meta, nowMs = nowMs, onOpen = onOpen)
                }
            }
            if (brief.needsAttention.isEmpty() && brief.working.isEmpty()) {
                BasicText(
                    text = stringResource(R.string.brief_no_attention),
                    modifier = Modifier.padding(top = 14.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
            }
            if (brief.needsAttention.isNotEmpty()) {
                TextAction(
                    label = stringResource(R.string.brief_filter_attention),
                    onClick = { onFilter(ConversationFilter.NEEDS_ATTENTION) },
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .testTag("pulse-brief-filter"),
                )
            }
        }
    }
}

@Composable
private fun BriefDragHandle() {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 4.dp)
            .size(width = 32.dp, height = 4.dp)
            .background(palette.divider, CircleShape),
    )
}

@Composable
private fun BriefHeader(lastSyncAt: Long, nowMs: Long, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = stringResource(R.string.brief_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            if (lastSyncAt > 0) {
                BasicText(
                    text = stringResource(
                        R.string.pulse_updated,
                        elapsedLabel(elapsedSince((nowMs - lastSyncAt).coerceAtLeast(0L))),
                    ),
                    style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
                )
            }
        }
        TextAction(
            label = stringResource(R.string.action_close),
            onClick = onDismiss,
            modifier = Modifier.testTag("pulse-brief-close"),
        )
    }
}

@Composable
private fun BriefHero(brief: PulseBrief) {
    val palette = LocalPalette.current
    val attention = brief.attentionCount
    val headline = when {
        attention > 0 -> stringResource(R.string.brief_hero_needs, attention)
        brief.working.isNotEmpty() -> stringResource(R.string.brief_hero_working, brief.working.size)
        else -> stringResource(R.string.brief_hero_calm)
    }
    val body = when {
        attention > 0 -> stringResource(R.string.brief_body_needs)
        brief.working.isNotEmpty() -> stringResource(R.string.brief_body_working)
        else -> stringResource(R.string.brief_body_calm)
    }
    Column(Modifier.padding(top = 12.dp)) {
        BasicText(
            text = headline,
            style = TextStyle(
                color = if (attention > 0) palette.warning else palette.textPrimary,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        BasicText(
            text = body,
            modifier = Modifier.padding(top = 4.dp),
            style = TextStyle(color = palette.textSecondary, fontSize = 12.sp, lineHeight = 17.sp),
        )
    }
}

@Composable
private fun BriefOldest(meta: ConversationMeta, nowMs: Long, onOpen: (String) -> Unit) {
    val palette = LocalPalette.current
    val rowLabel = stringResource(R.string.cd_brief_row, meta.title)
    Column(
        modifier = Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.composer)
            .clickable(role = Role.Button, onClickLabel = rowLabel, onClick = { onOpen(meta.id) })
            .semantics { contentDescription = rowLabel }
            .padding(14.dp)
            .testTag("pulse-brief-oldest"),
    ) {
        BasicText(
            text = stringResource(R.string.brief_oldest),
            style = TextStyle(color = palette.warning, fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
        BasicText(
            text = meta.title,
            modifier = Modifier.padding(top = 3.dp),
            style = TextStyle(color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = briefSecondary(meta, nowMs),
            modifier = Modifier.padding(top = 2.dp),
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BriefRow(meta: ConversationMeta, nowMs: Long, onOpen: (String) -> Unit) {
    val palette = LocalPalette.current
    val rowLabel = stringResource(R.string.cd_brief_row, meta.title)
    Row(
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.composer)
            .clickable(role = Role.Button, onClickLabel = rowLabel, onClick = { onOpen(meta.id) })
            .semantics { contentDescription = rowLabel }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("pulse-brief-row-${meta.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = meta.title,
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = briefSecondary(meta, nowMs),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PulseBadge(state = pulseState(meta))
    }
}

@Composable
private fun briefSecondary(meta: ConversationMeta, nowMs: Long): String {
    val since = waitingSince(meta)
    if (since != Long.MAX_VALUE) {
        return stringResource(
            R.string.brief_waiting_for,
            elapsedLabel(elapsedSince((nowMs - since).coerceAtLeast(0L))),
        )
    }
    return stringResource(pulseStateLabelRes(pulseState(meta)))
}

@Composable
private fun BriefSectionHeader(text: String) {
    val palette = LocalPalette.current
    BasicText(
        text = text,
        modifier = Modifier.padding(top = 16.dp),
        style = TextStyle(
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}
