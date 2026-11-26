package dev.rollink.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.ui.components.ToggleRow

/** Enough to recognise the memory at a glance without laying out thousands of characters. */
private const val PREVIEW_CHARS = 400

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
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            BasicText(
                text = "Pengaturan",
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(12.dp))
            InfoRow("Masuk sebagai", state.signedInAs ?: "—")
            InfoRow("Percakapan", state.conversationId?.take(8)?.plus("…") ?: "—")
            InfoRow("Sandbox", state.sandboxStatus ?: "—")
            InfoRow(
                "Koneksi",
                when (state.connection) {
                    Connection.LIVE -> "langsung (WebSocket)"
                    Connection.POLLING -> "polling"
                    Connection.CONNECTING -> "menyambung"
                    Connection.OFFLINE -> "offline"
                },
            )
            Divider()
            ToggleRow(
                label = "Tetap terhubung di latar",
                checked = state.backgroundEnabled,
                onCheckedChange = onToggleBackground,
                description = "Notifikasi kecil senyap menjaga koneksi agar balasan masuk saat " +
                    "aplikasi ditutup. Bisa di-swipe dari panel notifikasi.",
            )
            Divider()
            ToggleRow(
                label = "Memori bersama",
                checked = state.memoryEnabled,
                onCheckedChange = onToggleMemory,
                description = "Memori yang ditulis agen di sandbox-nya (MEMORY.md) disimpan ke akun " +
                    "dan disuntikkan ke percakapan baru. Hanya agen yang dapat memperbarui isinya.",
            )
            if (state.memoryEnabled) {
                // Laying out the whole (often multi-thousand character) memory on every
                // recomposition made the switch feel stuck, so show a short excerpt.
                val preview = remember(state.memoryContext) {
                    val text = state.memoryContext
                    if (text.length > PREVIEW_CHARS) text.take(PREVIEW_CHARS).trimEnd() + "…" else text
                }
                BasicText(
                    text = "Isi memori · ${state.memoryContext.length} karakter" +
                        if (state.memoryContext.length > PREVIEW_CHARS) " (cuplikan)" else "",
                    modifier = Modifier.padding(top = 10.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .background(palette.background, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    BasicText(
                        text = preview.ifBlank { "Belum ada memori yang ditulis agen." },
                        style = TextStyle(color = palette.textPrimary, fontSize = 13.sp, lineHeight = 18.sp),
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Divider()
            TextAction(label = "Laporkan masalah", onClick = { showCrashReport = true })
            Divider()
            Row(modifier = Modifier.fillMaxWidth()) {
                TextAction(label = "Sinkronkan", onClick = onRefresh)
                Box(modifier = Modifier.weight(1f))
                TextAction(label = "Sesi baru", onClick = onStartFresh, color = palette.danger)
                TextAction(label = "Keluar", onClick = onLogout, color = palette.danger)
            }
        }
    }
    if (showCrashReport) CrashReportDialog(onDismiss = { showCrashReport = false })
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = LocalPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
        )
        BasicText(
            text = value,
            style = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
        )
    }
}

@Composable
private fun Divider() {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
            .background(palette.divider),
    )
}
