package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.LocalPalette

@Composable
fun ChatComposer(
    value: String,
    sending: Boolean = false,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.background)
            // union(), not imePadding() + navigationBarsPadding(): the IME inset already
            // covers the navigation bar, so adding both leaves a gap above the keyboard.
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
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
        SendButton(enabled = value.isNotBlank() && !sending, onClick = onSend)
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
            painter = painterResource(
                if (enabled) R.drawable.ic_send else R.drawable.ic_mic,
            ),
            contentDescription = stringResource(
                if (enabled) R.string.cd_send else R.string.cd_attach,
            ),
            tint = palette.textOnBrand,
            modifier = Modifier.size(22.dp),
        )
    }
}
