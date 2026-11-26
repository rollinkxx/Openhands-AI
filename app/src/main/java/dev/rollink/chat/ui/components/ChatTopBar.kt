package dev.rollink.chat.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import dev.rollink.chat.domain.contextPercent
import dev.rollink.chat.domain.formatTokenCount
import dev.rollink.chat.ui.ConversationAvatar
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.conversationColor
import dev.rollink.chat.util.Initials

@Composable
fun ChatTopBar(
    header: ChatHeaderState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPauseAgent: () -> Unit,
    onResumeAgent: () -> Unit,
    onContextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.brand)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(
            drawableRes = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack,
        )
        ConversationAvatar(
            initials = Initials.of(header.title),
            color = conversationColor(header.conversationId),
            modifier = Modifier.padding(start = 2.dp),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .testTag("settings-title")
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = header.title,
                    style = TextStyle(
                        color = palette.textOnBrand,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = header.subtitle,
                        modifier = Modifier.weight(1f, fill = false),
                        style = TextStyle(color = palette.textOnBrand, fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (header.showTyping) {
                        Spacer(Modifier.width(5.dp))
                        TypingDots(description = stringResource(R.string.cd_agent_working))
                    }
                }
            }
            TintedIcon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.cd_open_settings),
                tint = palette.textOnBrand.copy(alpha = 0.8f),
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp),
            )
        }
        if (header.agentRunning || header.agentPaused) {
            BarIcon(
                drawableRes = if (header.agentRunning) R.drawable.ic_pause else R.drawable.ic_play,
                contentDescription = stringResource(
                    if (header.agentRunning) R.string.cd_pause_agent else R.string.cd_resume_agent,
                ),
                onClick = if (header.agentRunning) onPauseAgent else onResumeAgent,
                busy = header.agentActionBusy,
            )
        }
        ContextBadge(
            contextWindow = header.contextWindow,
            perTurnToken = header.perTurnToken,
            onClick = onContextClick,
        )
    }
}

@Composable
private fun ContextBadge(contextWindow: Int, perTurnToken: Int, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val percent = contextPercent(perTurnToken, contextWindow)
    val primary = percent?.let { stringResource(R.string.context_percent, it) }
        ?: stringResource(R.string.context_short)
    val secondary = if (contextWindow > 0) {
        stringResource(
            R.string.context_ratio,
            formatTokenCount(perTurnToken),
            formatTokenCount(contextWindow),
        )
    } else {
        stringResource(R.string.context_unknown_short)
    }
    val description = stringResource(R.string.cd_context_window)
    Column(
        modifier = Modifier
            .width(64.dp)
            .height(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("context-badge"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = primary,
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
        )
        BasicText(
            text = secondary,
            style = TextStyle(color = palette.textOnBrand.copy(alpha = 0.78f), fontSize = 9.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TypingDots(description: String? = null) {
    val palette = LocalPalette.current
    val transition = rememberInfiniteTransition(label = "header-typing")
    Row(
        modifier = Modifier
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .testTag("header-typing"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600, delayMillis = index * 160),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "header-dot$index",
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .background(palette.textOnBrand.copy(alpha = alpha), CircleShape),
            )
        }
    }
}

@Composable
private fun BarIcon(drawableRes: Int, contentDescription: String, onClick: () -> Unit, busy: Boolean = false) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            TypingDots()
        } else {
            TintedIcon(
                painter = painterResource(drawableRes),
                contentDescription = null,
                tint = palette.textOnBrand,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
