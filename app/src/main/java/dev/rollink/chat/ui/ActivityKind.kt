package dev.rollink.chat.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.rollink.chat.R

/**
 * What a tool call amounts to, in words a reader understands. The server sends either a raw
 * tool name ("str_replace_editor") or an English/Indonesian summary, so both are mapped.
 */
internal enum class ActivityKind { COMMAND, PLANNING, EDITING, READING, SEARCHING, FINISHING, GENERIC }

/**
 * First match wins: "execute_bash" must be a command, not an edit, and "str_replace_editor"
 * must be an edit, not a read. Ordering is the whole rule, so it stays a list.
 */
private val ACTIVITY_RULES: List<Pair<ActivityKind, List<String>>> = listOf(
    ActivityKind.COMMAND to listOf(
        "terminal", "bash", "shell", "command", "execute", "exec", "gradle", "pytest", "npm", "menjalankan", "jalan",
    ),
    ActivityKind.PLANNING to listOf(
        "task_tracker", "plan", "todo", "rencana", "menyusun", "susun",
    ),
    ActivityKind.EDITING to listOf(
        "str_replace", "editor", "edit", "write", "create", "insert", "patch", "apply_diff", "mengedit", "menulis",
    ),
    ActivityKind.READING to listOf(
        "read", "view", "cat ", "open_file", "membaca", "baca",
    ),
    ActivityKind.SEARCHING to listOf(
        "search", "grep", "glob", "find", "list_dir", "mencari", "cari",
    ),
    ActivityKind.FINISHING to listOf(
        "finish", "done", "complete", "summar", "think", "reason", "menyelesaikan", "selesai",
    ),
)

internal fun activityKind(raw: String): ActivityKind {
    val text = raw.lowercase()
    if (text.isBlank()) return ActivityKind.GENERIC
    ACTIVITY_RULES.forEach { (kind, needles) ->
        if (needles.any { it in text }) return kind
    }
    return ActivityKind.GENERIC
}

/** Null means "no better words than what the server already said". */
internal fun activityLabelRes(kind: ActivityKind): Int? = when (kind) {
    ActivityKind.COMMAND -> R.string.activity_status_command
    ActivityKind.PLANNING -> R.string.activity_status_planning
    ActivityKind.EDITING -> R.string.activity_status_editing
    ActivityKind.READING -> R.string.activity_status_reading
    ActivityKind.SEARCHING -> R.string.activity_status_searching
    ActivityKind.FINISHING -> R.string.activity_status_finishing
    ActivityKind.GENERIC -> null
}

@Composable
internal fun activityLabel(raw: String): String = activityLabelRes(activityKind(raw))?.let { stringResource(it) } ?: raw
