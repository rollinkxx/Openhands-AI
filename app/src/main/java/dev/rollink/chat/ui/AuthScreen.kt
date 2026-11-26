package dev.rollink.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.BuildConfig
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.ui.components.PrimaryButton
import dev.rollink.chat.ui.components.TextAction

@Composable
fun AuthScreen(state: ChatUiState, onLogin: (String) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    var token by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    Column(modifier = modifier.fillMaxSize().background(palette.background)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.brand)
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            BasicText(
                text = stringResource(R.string.app_name),
                style = TextStyle(
                    color = palette.textOnBrand,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.auth_subtitle),
                style = TextStyle(color = palette.textOnBrand, fontSize = 13.sp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(24.dp),
        ) {
            BasicText(
                text = stringResource(R.string.auth_token_label),
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.composer, RoundedCornerShape(12.dp))
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = token,
                    onValueChange = { token = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(palette.brand),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.padding(vertical = 10.dp)) {
                            if (token.isEmpty()) {
                                BasicText(
                                    text = stringResource(R.string.auth_token_hint),
                                    style = TextStyle(color = palette.textSecondary, fontSize = 15.sp),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                TextAction(
                    label = stringResource(R.string.auth_paste),
                    onClick = { clipboard.getText()?.text?.let { token = it.trim() } },
                )
            }
            Spacer(Modifier.height(10.dp))
            BasicText(
                text = stringResource(R.string.auth_keystore_note),
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp, lineHeight = 17.sp),
            )

            if (state.authError != null) {
                Spacer(Modifier.height(16.dp))
                BasicText(
                    text = state.authError,
                    style = TextStyle(color = palette.danger, fontSize = 13.sp, lineHeight = 18.sp),
                )
            }

            Spacer(Modifier.height(22.dp))
            PrimaryButton(
                label = if (state.authBusy) {
                    stringResource(R.string.auth_checking)
                } else {
                    stringResource(R.string.auth_sign_in)
                },
                enabled = token.isNotBlank() && !state.authBusy,
                onClick = { onLogin(token) },
            )
            Spacer(Modifier.height(24.dp))
            BasicText(
                text = stringResource(R.string.auth_one_chat_note),
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp, lineHeight = 17.sp),
            )
        }

        BasicText(
            text = stringResource(R.string.auth_version, BuildConfig.VERSION_NAME),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(24.dp),
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
        )
    }
}
