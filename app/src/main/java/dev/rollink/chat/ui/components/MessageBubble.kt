package dev.rollink.chat.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import dev.rollink.chat.data.ImageAuth
import dev.rollink.chat.data.ImageUrls
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.linkify
import dev.rollink.chat.util.Redact

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    text: String,
    time: String,
    mine: Boolean,
    modifier: Modifier = Modifier,
    state: SendState? = null,
    images: List<String> = emptyList(),
    imageAuth: ImageAuth = ImageAuth(),
    actions: MessageBubbleActions = MessageBubbleActions(),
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
                .shadow(2.dp, shape)
                .background(if (mine) palette.bubbleOut else palette.bubbleIn, shape)
                .then(
                    if (actions.onClick != null || actions.onLongPress != null) {
                        // A bubble is tappable for selection, so it has to be tall enough to hit.
                        Modifier
                            .heightIn(min = 48.dp)
                            .combinedClickable(
                                onClick = { actions.onClick?.invoke() },
                                onLongClick = { actions.onLongPress?.invoke() },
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
                        text = linkify(text, palette.link, palette.dateChip),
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
                        imageAuth = imageAuth,
                        onClick = actions.onImageClick,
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
private fun MessageImage(
    image: String,
    imageAuth: ImageAuth,
    onClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(6.dp)
    val resolved = ImageUrls.resolveOrNull(image, imageAuth.baseUrl)
    if (resolved == null) {
        Box(
            modifier = modifier
                .widthIn(min = 96.dp, max = 280.dp)
                .heightIn(min = 96.dp, max = 260.dp)
                .clip(shape)
                .background(palette.composer)
                .testTag("message-image"),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = stringResource(R.string.image_unavailable),
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
            )
        }
        return
    }
    val request = ImageRequest.Builder(context).data(resolved).crossfade(true)
    ImageUrls.sessionKeyFor(resolved, imageAuth.baseUrl, imageAuth.sessionKey)?.let { key ->
        request.addHeader("X-Session-API-Key", key)
    }
    SubcomposeAsyncImage(
        model = request.build(),
        contentDescription = stringResource(R.string.cd_image_message),
        modifier = modifier
            .widthIn(min = 96.dp, max = 280.dp)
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
                    .widthIn(min = 96.dp, max = 280.dp)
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
                    .widthIn(min = 96.dp, max = 280.dp)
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
fun ActivityChip(
    label: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    detail: String = "",
) {
    val palette = LocalPalette.current
    val text = pluralStringResource(R.plurals.activity_chip, count, count, label)
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .testTag("activity-chip"),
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
            if (busy) {
                Spacer(Modifier.width(6.dp))
                TypingDots(
                    description = stringResource(R.string.cd_agent_working),
                    tint = palette.textSecondary,
                    tag = "activity-typing",
                )
            }
        }
        if (detail.isNotBlank()) {
            Box(
                modifier = Modifier
                    .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
                    .background(palette.bubbleIn, RoundedCornerShape(8.dp))
                    .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("activity-detail-card"),
            ) {
                BasicText(
                    text = detail,
                    modifier = Modifier.testTag("activity-detail"),
                    style = TextStyle(
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val MAX_REASONING_DISPLAY = 4_000

/**
 * Reasoning is part of the transcript so a long tool run does not leave an empty chat.
 * The full text is capped and scrolls inside the block; collapsing keeps the transcript short.
 */
@Composable
fun ThinkingBubble(text: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    var expanded by rememberSaveable { mutableStateOf(true) }
    // Reasoning can quote file contents or commands; redact before it reaches the screen.
    val display = Redact.text(text).take(MAX_REASONING_DISPLAY).ifBlank { "…" }
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)) {
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { expanded = !expanded }
                .testTag("thinking-toggle")
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = stringResource(R.string.thinking_title),
                style = TextStyle(
                    color = palette.brand,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = stringResource(
                    if (expanded) R.string.thinking_hide else R.string.thinking_show,
                ),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            )
        }
        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .background(palette.dateChip, RoundedCornerShape(8.dp))
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = display,
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                )
            }
        } else {
            BasicText(
                text = display.lineSequence().take(2).joinToString("\n"),
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp),
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StreamingBubble(text: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .shadow(2.dp, shape)
                .background(palette.bubbleIn, shape)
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
