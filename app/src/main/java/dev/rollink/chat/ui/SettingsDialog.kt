package dev.rollink.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.window.Dialog
import dev.rollink.chat.BuildConfig
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.ui.components.TintedIcon
import dev.rollink.chat.ui.components.ToggleRow

/** Enough to recognise the memory at a glance without laying out thousands of characters. */
private const val PREVIEW_CHARS = 400

/**
 * Settings grouped by what the reader is trying to do. Diagnostics live inside the collapsible
 * "Tentang" block, so version, connection and ids no longer outrank the two real switches.
 */
@Composable
fun SettingsDialog(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onToggleBackground: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onStartFresh: () -> Unit,
    onRefresh: () -> Unit,
    onToggleMemory: (Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    var showCrashReport by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .testTag("settings-card")
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        ) {
            BasicText(
                text = stringResource(R.string.settings_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )

            SectionTitle(stringResource(R.string.settings_section_account))
            InfoRow(stringResource(R.string.settings_signed_in_as), state.signedInAs ?: "—")
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                TextAction(
                    label = stringResource(R.string.settings_sign_out),
                    onClick = onLogout,
                    color = palette.danger,
                )
            }

            Divider()
            SectionTitle(stringResource(R.string.settings_section_preferences))
            ToggleRow(
                label = stringResource(R.string.settings_background_label),
                checked = state.backgroundEnabled,
                onCheckedChange = onToggleBackground,
                description = stringResource(R.string.settings_background_desc),
            )
            Divider()
            ToggleRow(
                label = stringResource(R.string.settings_memory_label),
                checked = state.memoryEnabled,
                onCheckedChange = onToggleMemory,
                description = stringResource(R.string.settings_memory_desc),
            )
            if (state.memoryEnabled) {
                // Laying out the whole (often multi-thousand character) memory on every
                // recomposition made the switch feel stuck, so show a short excerpt.
                val preview = remember(state.memoryContext) {
                    val text = state.memoryContext
                    if (text.length > PREVIEW_CHARS) text.take(PREVIEW_CHARS).trimEnd() + "…" else text
                }
                BasicText(
                    text = if (state.memoryContext.length > PREVIEW_CHARS) {
                        stringResource(R.string.settings_memory_chars_excerpt, state.memoryContext.length)
                    } else {
                        stringResource(R.string.settings_memory_chars, state.memoryContext.length)
                    },
                    modifier = Modifier.padding(top = 6.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .background(palette.background, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                ) {
                    BasicText(
                        text = preview.ifBlank { stringResource(R.string.settings_memory_empty) },
                        style = TextStyle(color = palette.textPrimary, fontSize = 12.sp, lineHeight = 16.sp),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Divider()
            SectionTitle(stringResource(R.string.settings_section_help))
            TextAction(label = stringResource(R.string.settings_report), onClick = { showCrashReport = true })
            AboutRow(open = aboutOpen, onToggle = { aboutOpen = !aboutOpen })
            if (aboutOpen) {
                InfoRow(
                    stringResource(R.string.settings_version),
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                )
                InfoRow(
                    stringResource(R.string.settings_connection),
                    when (state.connection) {
                        Connection.LIVE -> stringResource(R.string.settings_connection_live)
                        Connection.POLLING -> stringResource(R.string.settings_connection_polling)
                        Connection.CONNECTING -> stringResource(R.string.settings_connection_connecting)
                        Connection.OFFLINE -> stringResource(R.string.settings_connection_offline)
                    },
                )
                InfoRow(stringResource(R.string.settings_sandbox), state.sandboxStatus ?: "—")
                InfoRow(
                    stringResource(R.string.settings_conversation),
                    state.conversationId?.take(8)?.plus("…") ?: "—",
                )
            }

            // Session actions are rare and destructive; they sit below the sections instead of
            // competing with the everyday switches.
            Divider()
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                TextAction(
                    label = stringResource(R.string.settings_sync),
                    onClick = onRefresh,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.weight(1f))
                TextAction(
                    label = stringResource(R.string.settings_new_session),
                    onClick = onStartFresh,
                    color = palette.danger,
                )
            }
        }
    }
    if (showCrashReport) CrashReportDialog(onDismiss = { showCrashReport = false })
}

@Composable
private fun SectionTitle(text: String) {
    val palette = LocalPalette.current
    BasicText(
        text = text,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
        style = TextStyle(
            color = palette.brand,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

@Composable
private fun AboutRow(open: Boolean, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    val description = stringResource(R.string.cd_toggle_about)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onToggle)
            .semantics { contentDescription = description }
            .testTag("settings-about"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stringResource(R.string.settings_about),
            modifier = Modifier.weight(1f),
            style = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
        )
        TintedIcon(
            painter = painterResource(R.drawable.ic_arrow_down),
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier
                .size(16.dp)
                .rotate(if (open) 180f else -90f),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = LocalPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
        )
        BasicText(
            text = value,
            style = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
        )
    }
}

@Composable
private fun Divider() {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(1.dp)
            .background(palette.divider),
    )
}
