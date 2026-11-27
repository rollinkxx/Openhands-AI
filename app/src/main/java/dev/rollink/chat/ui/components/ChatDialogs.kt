package dev.rollink.chat.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import dev.rollink.chat.R
import dev.rollink.chat.data.ImageAuth
import dev.rollink.chat.data.ImageUrls
import dev.rollink.chat.domain.contextPercent
import dev.rollink.chat.domain.formatTokenCount
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.util.Redact

private const val MAX_REASONING_DISPLAY = 4_000

/**
 * Full agent reasoning, opened only from the transcript chip. The text is redacted and capped
 * before it is drawn, and it scrolls inside the sheet instead of pushing the transcript.
 */
@Composable
fun ThinkingDialog(text: String, onCopy: (String) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val display = Redact.text(text).take(MAX_REASONING_DISPLAY).ifBlank { "…" }
    BackHandler(onBack = onDismiss)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .clickable(onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(palette.bubbleIn, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp)
                .testTag("thinking-dialog"),
        ) {
            BasicText(
                text = stringResource(R.string.thinking_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .heightIn(max = 360.dp)
                    .background(palette.background, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
                    .testTag("thinking-body"),
            ) {
                BasicText(
                    text = display,
                    style = TextStyle(color = palette.textPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(label = stringResource(R.string.action_copy), onClick = { onCopy(display) })
                TextAction(
                    label = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
fun ContextWindowDialog(contextWindow: Int, perTurnToken: Int, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val percent = contextPercent(perTurnToken, contextWindow)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .background(palette.composer, RoundedCornerShape(16.dp))
                .padding(20.dp)
                .testTag("context-dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = stringResource(R.string.context_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            if (percent == null) {
                BasicText(
                    text = stringResource(R.string.context_unknown),
                    style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
                )
            } else {
                BasicText(
                    text = stringResource(R.string.context_used, percent, 100 - percent),
                    style = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(palette.divider, RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(percent / 100f)
                            .height(8.dp)
                            .background(palette.brand, RoundedCornerShape(4.dp)),
                    )
                }
                BasicText(
                    text = stringResource(
                        R.string.context_tokens,
                        formatTokenCount(perTurnToken),
                        formatTokenCount(contextWindow),
                    ),
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                BasicText(
                    text = stringResource(R.string.action_close),
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    style = TextStyle(
                        color = palette.brand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

@Composable
fun ImageViewerDialog(image: String, imageAuth: ImageAuth = ImageAuth(), onDismiss: () -> Unit) {
    val closeLabel = stringResource(R.string.image_close)
    val resolved = ImageUrls.resolveOrNull(image, imageAuth.baseUrl)
    val request = resolved?.let { url ->
        ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).apply {
            ImageUrls.sessionKeyFor(url, imageAuth.baseUrl, imageAuth.sessionKey)?.let { key ->
                addHeader("X-Session-API-Key", key)
            }
        }.build()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(role = Role.Button, onClickLabel = closeLabel, onClick = onDismiss)
                .semantics { contentDescription = closeLabel }
                .testTag("image-viewer"),
            contentAlignment = Alignment.Center,
        ) {
            if (request == null) {
                BasicText(
                    text = stringResource(R.string.image_unavailable),
                    style = TextStyle(color = Color.White, fontSize = 14.sp),
                )
            } else {
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = stringResource(R.string.cd_image_message),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    loading = {
                        BasicText(
                            text = "…",
                            style = TextStyle(color = Color.White, fontSize = 24.sp),
                        )
                    },
                    error = {
                        BasicText(
                            text = stringResource(R.string.image_unavailable),
                            style = TextStyle(color = Color.White, fontSize = 14.sp),
                        )
                    },
                )
            }
        }
    }
}
