package dev.rollink.chat.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.ui.LocalPalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    text: String,
    time: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
    state: SendState? = null,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 8.dp,
        bottomStart = if (mine) 8.dp else 2.dp,
        bottomEnd = if (mine) 2.dp else 8.dp,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(if (mine) palette.bubbleOut else palette.bubbleIn, shape)
                .then(
                    if (onClick != null || onLongPress != null) {
                        // A bubble is tappable for selection, so it has to be tall enough to hit.
                        Modifier
                            .heightIn(min = 48.dp)
                            .combinedClickable(
                                onClick = { onClick?.invoke() },
                                onLongClick = { onLongPress?.invoke() },
                            )
                    } else {
                        Modifier
                    },
                )
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 5.dp),
        ) {
            Column {
                BasicText(
                    text = text,
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                    ),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = when (state) {
                            SendState.FAILED -> "$time · gagal, ketuk untuk kirim ulang"
                            SendState.SENDING -> "$time · mengirim"
                            else -> time
                        },
                        style = TextStyle(
                            color = if (state == SendState.FAILED) palette.danger else palette.textSecondary,
                            fontSize = 11.sp,
                        ),
                    )
                    if (mine && state == SendState.SENT) {
                        BasicText(
                            text = " ✓✓",
                            style = TextStyle(color = palette.tick, fontSize = 11.sp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The agent's reasoning, kept short in the transcript: three lines, then a tap opens the
 * whole text. It is deliberately quieter than a bubble — it is not a reply.
 */
@Composable
fun ThinkingRow(text: String, time: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(palette.dateChip, RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            BasicText(
                text = "Thinking · $time",
                style = TextStyle(color = palette.textSecondary, fontSize = 10.sp),
            )
            BasicText(
                text = text,
                modifier = Modifier.padding(top = 2.dp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
            )
        }
    }
}

@Composable
fun ActivityChip(label: String, count: Int, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val text = if (count > 1) "$count aktivitas · $label" else "aktivitas · $label"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(palette.dateChip, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            BasicText(
                text = text,
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TypingBubble(label: String? = null, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent-typing")
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Row(
            modifier = Modifier
                .background(palette.bubbleIn, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (label != null) {
                BasicText(
                    text = label,
                    modifier = Modifier.widthIn(max = 220.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
            }
            repeat(3) { index ->
                val alpha by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600, delayMillis = index * 160),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "dot$index",
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(palette.textSecondary.copy(alpha = alpha), CircleShape),
                )
            }
        }
    }
}

@Composable
fun StreamingBubble(text: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(
                    palette.bubbleIn,
                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 8.dp),
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            BasicText(
                text = "$text▍",
                style = TextStyle(color = palette.textPrimary, fontSize = 15.sp, lineHeight = 20.sp),
            )
        }
    }
}

@Composable
fun DateChip(text: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .background(palette.dateChip, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            BasicText(
                text = text,
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            )
        }
    }
}
