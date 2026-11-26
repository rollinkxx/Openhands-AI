package dev.rollink.chat.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.rollink.chat.R
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.util.CrashReporter

/**
 * Shows the newest crash report that the app wrote for itself. Nothing is sent anywhere
 * automatically: the user copies or shares it on purpose, and can delete it here.
 */
@Composable
fun CrashReportDialog(onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val reporter = remember(context) {
        CrashReporter(CrashReporter.reportsDir(context)) { "" }
    }
    var report by remember { mutableStateOf(reporter.latest()) }
    val count = remember(report) { reporter.pending().size }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            BasicText(
                text = stringResource(R.string.report_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(8.dp))
            if (report == null) {
                BasicText(
                    text = stringResource(R.string.report_empty),
                    style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
                )
            } else {
                BasicText(
                    text = if (count > 1) {
                        stringResource(R.string.report_count_plural, count)
                    } else {
                        stringResource(R.string.report_latest)
                    },
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(palette.background, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .height(220.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    BasicText(
                        text = report.orEmpty(),
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        ),
                    )
                }
                BasicText(
                    text = stringResource(R.string.report_redacted_note),
                    modifier = Modifier.padding(top = 8.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                )
            }
            Spacer(Modifier.height(14.dp))
            val shareSubject = stringResource(R.string.report_share_subject)
            val shareChooser = stringResource(R.string.report_share_chooser)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (report != null) {
                    TextAction(label = stringResource(R.string.report_share), onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                            .putExtra(Intent.EXTRA_TEXT, report)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(send, shareChooser),
                            )
                        }
                    })
                    TextAction(label = stringResource(R.string.action_copy), onClick = {
                        clipboard.setText(AnnotatedString(report.orEmpty()))
                    })
                    TextAction(
                        label = stringResource(R.string.action_delete),
                        color = palette.danger,
                        onClick = {
                            reporter.clear()
                            report = null
                        },
                    )
                }
                Box(modifier = Modifier.weight(1f))
                TextAction(label = stringResource(R.string.action_close), onClick = onDismiss)
            }
        }
    }
}
