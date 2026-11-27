package dev.rollink.chat.ui.components

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.AttachmentRules
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.ui.LocalPalette

@Suppress("LongParameterList", "LongMethod")
@Composable
fun ChatComposer(
    value: String,
    sending: Boolean = false,
    attachments: List<OutgoingAttachment> = emptyList(),
    attachmentBusy: Boolean = false,
    attachmentError: String? = null,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit = {},
    onAttachImages: () -> Unit = {},
    onRemoveAttachment: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    var attachMenuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.background)
            // union(), not imePadding() + navigationBarsPadding(): the IME inset already
            // covers the navigation bar, so adding both leaves a gap above the keyboard.
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
    ) {
        if (attachments.isNotEmpty()) {
            AttachmentStrip(attachments = attachments, onRemove = onRemoveAttachment)
        }
        if (attachmentBusy) {
            BasicText(
                text = stringResource(R.string.attach_reading),
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            )
        }
        attachmentError?.let { error ->
            BasicText(
                text = error,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                style = TextStyle(color = palette.danger, fontSize = 11.sp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            // One attach button keeps the text field wide on small screens. The two
            // choices stay one tap away in a small menu instead of two permanent icons.
            Box {
                ComposerIconButton(
                    drawableRes = R.drawable.ic_attach,
                    contentDescription = stringResource(R.string.cd_attach),
                    tag = "attach-button",
                    enabled = !sending && !attachmentBusy,
                    onClick = { attachMenuOpen = true },
                )
                DropdownMenu(
                    expanded = attachMenuOpen,
                    onDismissRequest = { attachMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.attach_image_label)) },
                        leadingIcon = {
                            TintedIcon(
                                painter = painterResource(R.drawable.ic_image),
                                contentDescription = null,
                                tint = palette.icon,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            attachMenuOpen = false
                            onAttachImages()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.attach_file_label)) },
                        leadingIcon = {
                            TintedIcon(
                                painter = painterResource(R.drawable.ic_attach),
                                contentDescription = null,
                                tint = palette.icon,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            attachMenuOpen = false
                            onAttach()
                        },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .background(palette.composer, RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    // The field itself is the tap target, so it has to reach 48dp even though the
                    // text is only one line tall.
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 16.sp),
                    cursorBrush = SolidColor(palette.brand),
                    singleLine = false,
                    maxLines = 5,
                    // Enter must add a line break; only the send button submits.
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (value.isEmpty()) {
                                BasicText(
                                    text = stringResource(R.string.composer_hint),
                                    style = TextStyle(
                                        color = palette.textSecondary,
                                        fontSize = 16.sp,
                                    ),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
            Spacer(Modifier.width(8.dp))
            SendButton(
                enabled = (value.isNotBlank() || attachments.isNotEmpty()) && !sending,
                onClick = onSend,
            )
        }
    }
}

@Composable
private fun AttachmentStrip(attachments: List<OutgoingAttachment>, onRemove: (Int) -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        attachments.forEachIndexed { index, attachment ->
            val removeLabel = stringResource(R.string.attach_remove, attachment.name)
            Row(
                modifier = Modifier
                    .background(palette.composer, RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (AttachmentRules.isImage(attachment.mimeType)) {
                    val thumb = remember(attachment) { thumbnail(attachment.bytes) }
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = attachment.name,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                }
                BasicText(
                    text = attachment.name,
                    style = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = Formatter.formatShortFileSize(context, attachment.size.toLong()),
                    style = TextStyle(color = palette.textSecondary, fontSize = 10.sp),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(role = Role.Button) { onRemove(index) }
                        .semantics { contentDescription = removeLabel }
                        .testTag("attachment-remove"),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "×",
                        style = TextStyle(color = palette.textSecondary, fontSize = 16.sp),
                    )
                }
            }
        }
    }
}

private const val THUMBNAIL_MAX_PX = 96

private fun thumbnail(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (
        bounds.outWidth / (sample * 2) >= THUMBNAIL_MAX_PX &&
        bounds.outHeight / (sample * 2) >= THUMBNAIL_MAX_PX
    ) {
        sample *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )?.asImageBitmap()
}

@Composable
private fun ComposerIconButton(
    drawableRes: Int,
    contentDescription: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(palette.composer, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(
            painter = painterResource(drawableRes),
            contentDescription = contentDescription,
            tint = if (enabled) palette.textSecondary else palette.icon.copy(alpha = 0.25f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(
                if (enabled) palette.brand else palette.icon.copy(alpha = 0.25f),
                CircleShape,
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(
            painter = painterResource(R.drawable.ic_send),
            contentDescription = stringResource(R.string.cd_send),
            tint = palette.textOnBrand,
            modifier = Modifier.size(22.dp),
        )
    }
}
