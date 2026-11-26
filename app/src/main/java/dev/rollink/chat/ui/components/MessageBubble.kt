package dev.rollink.chat.ui.components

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import dev.rollink.chat.R
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.linkify

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    text: String,
    time: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
    state: SendState? = null,
    images: List<String> = emptyList(),
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onImageClick: ((String) -> Unit)? = null,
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
                if (text.isNotBlank()) {
                    BasicText(
                        text = linkify(text, palette.link),
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                        ),
                    )
                }
                images.forEach { image ->
                    MessageImage(
                        image = image,
                        onClick = onImageClick,
                        modifier = Modifier.padding(top = if (text.isBlank()) 0.dp else 6.dp),
                    )
                }
                BubbleFooter(time = time, mine = mine, state = state)
            }
        }
    }
}

@Composable
private fun BubbleFooter(time: String, mine: Boolean, state: SendState?) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.End,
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

@Composable
private fun MessageImage(image: String, onClick: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(6.dp)
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(context).data(image).crossfade(true).build(),
        contentDescription = stringResource(R.string.cd_image_message),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp, max = 260.dp)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.image_open),
                        onClick = { onClick(image) },
                    )
                } else {
                    Modifier
                },
            )
            .testTag("message-image"),
        contentScale = ContentScale.Fit,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .background(palette.divider.copy(alpha = 0.25f), shape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "…",
                    style = TextStyle(color = palette.textSecondary, fontSize = 18.sp),
                )
            }
        },
        error = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .background(palette.divider.copy(alpha = 0.25f), shape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = stringResource(R.string.image_unavailable),
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
            }
        },
    )
}

/** Compact activity summary for a conversation-list row. */
@Composable
fun ActivitySummaryChip(label: String, count: Int, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val text = pluralStringResource(R.plurals.activity_chip, count, count, label)
    Box(
        modifier = modifier
            .background(palette.dateChip, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .testTag("list-activity-chip"),
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One run of tool calls, summarised in a single row. The visual pill stays small, but the
 * clickable target is 48dp so it is reachable with a thumb.
 */
@Composable
fun ActivityChip(label: String, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val text = pluralStringResource(R.plurals.activity_chip, count, count, label)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("activity-chip")
            .padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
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
