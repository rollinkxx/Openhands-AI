package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.AgentTask
import dev.rollink.chat.domain.AgentTaskStatus
import dev.rollink.chat.ui.LocalPalette

/** The latest task_tracker plan, shown in the transcript with the same card language as activities. */
@Composable
fun TaskListCard(tasks: List<AgentTask>, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(12.dp)
    val done = tasks.count { it.status == AgentTaskStatus.DONE }
    val description = stringResource(R.string.cd_task_list)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .background(palette.bubbleIn, shape)
            .border(1.dp, palette.divider, shape)
            .padding(12.dp)
            .semantics { contentDescription = description }
            .testTag("task-list-card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = stringResource(R.string.task_list_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.task_list_progress, done, tasks.size),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
            )
        }
        tasks.forEach { task ->
            TaskRow(task = task, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun TaskRow(task: AgentTask, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val statusColor = when (task.status) {
        AgentTaskStatus.DONE -> palette.brand
        AgentTaskStatus.IN_PROGRESS -> palette.textPrimary
        AgentTaskStatus.TODO -> palette.textSecondary
    }
    val mark = when (task.status) {
        AgentTaskStatus.DONE -> stringResource(R.string.task_status_done_mark)
        AgentTaskStatus.IN_PROGRESS -> stringResource(R.string.task_status_in_progress_mark)
        AgentTaskStatus.TODO -> stringResource(R.string.task_status_todo_mark)
    }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        BasicText(
            text = mark,
            modifier = Modifier.width(20.dp),
            style = TextStyle(color = statusColor, fontSize = 14.sp),
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = task.title,
                style = TextStyle(
                    color = if (task.status == AgentTaskStatus.DONE) palette.textSecondary else palette.textPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.notes.isNotBlank()) {
                BasicText(
                    text = task.notes,
                    modifier = Modifier.padding(top = 1.dp),
                    style = TextStyle(color = palette.textSecondary, fontSize = 11.sp, lineHeight = 14.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
