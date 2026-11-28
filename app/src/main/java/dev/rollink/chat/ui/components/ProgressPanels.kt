package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.AgentProgress
import dev.rollink.chat.domain.AgentRunPhase
import dev.rollink.chat.domain.RateLimitState
import dev.rollink.chat.domain.UploadProgress
import dev.rollink.chat.ui.LocalPalette

/** Compact, non-blocking status rows above the transcript. */
@Composable
fun AgentProgressPanel(progress: AgentProgress, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val failed = progress.phase == AgentRunPhase.FAILED
    val waitingForUser = progress.phase == AgentRunPhase.WAITING_USER
    val working = progress.active && !waitingForUser
    val text = when {
        failed -> stringResource(R.string.agent_progress_failed, progress.failure.ifBlank { progress.activity })
        waitingForUser -> stringResource(R.string.agent_progress_waiting)
        progress.phase == AgentRunPhase.WAITING -> stringResource(R.string.agent_progress_waiting_agent)
        progress.activity.isNotBlank() -> progress.activity
        else -> stringResource(R.string.list_status_waiting)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (failed) palette.dateChip else palette.composer)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("agent-progress"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (working) {
            TypingDots(tint = palette.brand, tag = "agent-progress-dots")
        } else {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(if (failed) palette.danger else palette.warning, CircleShape),
            )
        }
        BasicText(
            text = text,
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f, fill = false),
            style = TextStyle(
                color = if (failed) palette.danger else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        if (progress.steps > 0) {
            BasicText(
                text = stringResource(R.string.agent_progress_steps, progress.steps),
                modifier = Modifier.padding(start = 8.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
fun UploadPanel(upload: UploadProgress, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.composer)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("upload-progress"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = if (upload.cancelling) {
                    stringResource(R.string.upload_cancelling)
                } else {
                    stringResource(R.string.upload_progress, upload.fileName, upload.percent)
                },
                modifier = Modifier.weight(1f),
                style = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                maxLines = 1,
            )
            if (!upload.cancelling) {
                TextAction(
                    label = stringResource(R.string.upload_cancel),
                    onClick = onCancel,
                    color = palette.textSecondary,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(palette.divider, RoundedCornerShape(2.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(upload.fraction)
                    .height(4.dp)
                    .background(palette.brand, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
fun RateLimitPanel(rateLimit: RateLimitState, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val detail = when {
        rateLimit.retryAfterMs != null -> stringResource(
            R.string.rate_limit_retry,
            formatDuration(rateLimit.retryAfterMs),
        )
        rateLimit.message.isNotBlank() -> rateLimit.message
        else -> stringResource(R.string.rate_limit_quota)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.dateChip)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("rate-limit"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(
            text = stringResource(R.string.rate_limit_title),
            style = TextStyle(color = palette.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        )
        BasicText(
            text = detail,
            style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
        )
    }
}

@Composable
fun OutboxPanel(pending: Int, modifier: Modifier = Modifier) {
    if (pending <= 0) return
    val palette = LocalPalette.current
    BasicText(
        text = stringResource(R.string.outbox_pending, pending),
        modifier = modifier
            .fillMaxWidth()
            .background(palette.composer)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("outbox-pending"),
        style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
    )
}

private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L

private fun formatDuration(ms: Long): String {
    val seconds = (ms / MILLIS_PER_SECOND).coerceAtLeast(0)
    return when {
        seconds < SECONDS_PER_MINUTE -> "${seconds}s"
        seconds < SECONDS_PER_HOUR -> "${seconds / SECONDS_PER_MINUTE}m"
        else -> "${seconds / SECONDS_PER_HOUR}j"
    }
}
