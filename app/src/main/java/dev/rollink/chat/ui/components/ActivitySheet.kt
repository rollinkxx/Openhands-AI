package dev.rollink.chat.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.activityKind
import dev.rollink.chat.ui.activityLabelRes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val SHEET_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm")
private const val MAX_ENTRIES = 20

private fun sheetTime(timestampMs: Long): String =
    SHEET_TIME.format(Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()))

private data class TimelineEntry(val time: String, val label: String, val detail: String)

/**
 * The activity timeline lives behind the chip, in a bottom sheet: the transcript keeps one
 * compact row, and the raw command text only appears when it is asked for.
 */
@Composable
fun ActivitySheet(status: String, activities: List<ChatMessage>, onCopy: (String) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    BackHandler(onBack = onDismiss)
    val timeline = remember(activities, context) {
        activities.takeLast(MAX_ENTRIES).reversed().map { activity ->
            val labelRes = activityLabelRes(activityKind(activity.text))
            TimelineEntry(
                time = sheetTime(activity.timestampMs),
                label = when {
                    labelRes != null -> context.getString(labelRes)
                    activity.text.isNotBlank() -> activity.text
                    else -> context.getString(R.string.activity_fallback)
                },
                detail = activity.detail,
            )
        }
    }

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
                .navigationBarsPadding()
                .testTag("activity-sheet")
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        ) {
            BasicText(
                text = stringResource(R.string.activity_dialog_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = status,
                modifier = Modifier.padding(top = 2.dp),
                style = TextStyle(color = palette.brand, fontSize = 12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                text = stringResource(R.string.activity_timeline_title),
                modifier = Modifier.padding(top = 12.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            )
            Timeline(timeline = timeline)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(
                    label = stringResource(R.string.activity_sheet_copy),
                    onClick = {
                        onCopy(timeline.joinToString("\n") { "${it.time}  ${it.label}  ${it.detail}".trim() })
                    },
                    modifier = Modifier.testTag("activity-copy"),
                )
                TextAction(
                    label = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

/** The timeline scrolls on its own so a long run cannot push the sheet past the screen. */
@Composable
private fun Timeline(timeline: List<TimelineEntry>) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
            .testTag("activity-timeline"),
    ) {
        if (timeline.isEmpty()) {
            BasicText(
                text = stringResource(R.string.activity_dialog_empty),
                style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
            )
        }
        timeline.forEach { entry ->
            Column(Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = entry.time,
                        style = TextStyle(
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = entry.label,
                        style = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entry.detail.isNotBlank()) {
                    BasicText(
                        text = entry.detail,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("activity-detail"),
                        style = TextStyle(
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
