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
import androidx.compose.ui.graphics.Color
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
import dev.rollink.chat.domain.Connection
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
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val noRepoDescription = stringResource(R.string.cd_repo_none)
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
                .clickable(
                    onClickLabel = stringResource(R.string.cd_open_settings),
                    role = Role.Button,
                    onClick = onOpenSettings,
                )
                .testTag("settings-title")
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = header.title,
                    modifier = Modifier.weight(1f, fill = false),
                    style = TextStyle(
                        color = palette.textOnBrand,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (header.repoFullName.isNullOrBlank()) {
                    BasicText(
                        text = stringResource(R.string.repo_none_label),
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .testTag("repo-none-header")
                            .semantics { contentDescription = noRepoDescription },
                        style = TextStyle(
                            color = palette.textOnBrand.copy(alpha = 0.65f),
                            fontSize = 9.sp,
                        ),
                    )
                } else {
                    RepoBadge(
                        provider = header.repoProvider,
                        fullName = header.repoFullName,
                        branch = header.repoBranch,
                        onBrand = true,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .testTag("repo-chip-header"),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ConnectionDot(connection = header.connection, restHealthy = header.restHealthy)
                    Spacer(Modifier.width(5.dp))
                    BasicText(
                        text = header.subtitle,
                        modifier = Modifier.weight(1f, fill = false),
                        style = TextStyle(color = palette.textOnBrand, fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (header.showTyping) {
                        Spacer(Modifier.width(5.dp))
                        TypingDots(
                            description = stringResource(R.string.cd_agent_working),
                            tag = "header-typing",
                        )
                    }
                }
            }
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
        BarIcon(
            drawableRes = R.drawable.ic_search,
            contentDescription = stringResource(R.string.cd_search_chat),
            onClick = onSearch,
        )
        ContextBadge(
            contextWindow = header.contextWindow,
            perTurnToken = header.perTurnToken,
            onClick = onContextClick,
        )
    }
}

@Composable
private fun ConnectionDot(connection: Connection, restHealthy: Boolean) {
    val palette = LocalPalette.current
    val color = when {
        !restHealthy -> palette.danger
        connection == Connection.LIVE -> palette.online
        connection == Connection.POLLING -> palette.warning
        connection == Connection.CONNECTING -> palette.warning
        else -> palette.danger
    }
    val descriptionRes = when {
        !restHealthy -> R.string.cd_connection_offline
        connection == Connection.LIVE -> R.string.cd_connection_live
        connection == Connection.POLLING -> R.string.cd_connection_polling
        connection == Connection.CONNECTING -> R.string.cd_connection_connecting
        else -> R.string.cd_connection_offline
    }
    val description = stringResource(descriptionRes)
    if (connection == Connection.CONNECTING && restHealthy) {
        val transition = rememberInfiniteTransition(label = "connection-dot")
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "connection-dot-alpha\$",
        )
        Dot(color.copy(alpha = pulse), description)
    } else {
        Dot(color, description)
    }
}

@Composable
private fun Dot(color: Color, description: String) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .background(color, CircleShape)
            .semantics { contentDescription = description }
            .testTag("connection-dot"),
    )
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
