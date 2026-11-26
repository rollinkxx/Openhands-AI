package dev.rollink.chat.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.EchoRules
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.domain.statusLine
import dev.rollink.chat.ui.components.ActivityChip
import dev.rollink.chat.ui.components.ChatComposer
import dev.rollink.chat.ui.components.ChatTopBar
import dev.rollink.chat.ui.components.DateChip
import dev.rollink.chat.ui.components.MessageBubble
import dev.rollink.chat.ui.components.StreamingBubble
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.ui.components.TypingBubble
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

internal sealed interface ChatRow {
    data class Bubble(val message: ChatMessage) : ChatRow

    /** Consecutive tool calls, drawn as one chip that opens the full list when tapped. */
    data class Activities(val messages: List<ChatMessage>) : ChatRow
}

internal fun ChatRow.chatMessage(): ChatMessage = when (this) {
    is ChatRow.Bubble -> message
    is ChatRow.Activities -> messages.first()
}

internal fun ChatRow.key(): String = when (this) {
    is ChatRow.Bubble -> message.id
    is ChatRow.Activities -> "activities-${messages.first().id}"
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm")

private fun timeOf(timestampMs: Long): String =
    TIME_FORMAT.format(Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()))

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale("id", "ID"))

/**
 * The transcript is not only today: history opened from the server can be weeks old, so the
 * header shows the day of the oldest visible bubble instead of a fixed "HARI INI".
 */
internal fun transcriptDate(rows: List<ChatRow>, state: ChatUiState): String {
    val first = rows.firstOrNull()?.chatMessage()?.timestampMs
        ?: state.messages.firstOrNull()?.timestampMs
        ?: return "HARI INI"
    val day = Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (day) {
        today -> "HARI INI"
        today.minusDays(1) -> "KEMARIN"
        else -> DAY_FORMAT.format(day)
    }
}

/** Same rule as the repository, so the screen cannot hide a message the store kept. */
internal fun buildRows(state: ChatUiState): List<ChatRow> {
    val echoed = EchoRules.staleLocalCopies(state.messages).mapTo(HashSet()) { it.id }
    val rows = ArrayList<ChatRow>()
    val activityRun = ArrayList<ChatMessage>()

    fun flushActivities() {
        if (activityRun.isNotEmpty()) {
            rows += ChatRow.Activities(activityRun.toList())
            activityRun.clear()
        }
    }

    state.messages.forEach { message ->
        // Reasoning is stored for diagnostics but is not part of the transcript.
        if (message.id in echoed || message.kind == MessageKind.THINKING) return@forEach
        if (message.kind == MessageKind.ACTIVITY) {
            activityRun += message
        } else {
            flushActivities()
            rows += ChatRow.Bubble(message)
        }
    }
    flushActivities()
    return rows
}

@Composable
fun ChatScreen(
    state: ChatUiState,
    onSend: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onResend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onStartFresh: () -> Unit,
    onBack: () -> Unit,
    onLoadOlder: () -> Unit = {},
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val palette = LocalPalette.current
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val clipboard = remember {
        context.getSystemService(ClipboardManager::class.java)
    }

    fun copy(label: String, text: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        hint = label
    }

    LaunchedEffect(hint) {
        if (hint != null) {
            delay(1600)
            hint = null
        }
    }
    val rows = remember(state) { buildRows(state) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler { onBack() }
    // Opening the chat (including from a notification tap) must not pop the keyboard.
    LaunchedEffect(Unit) { keyboard?.hide() }

    // Instant, never animated: an animation is interrupted by the next history page and
    // leaves the list stranded mid-conversation, so opening a chat must land on the last row.
    // The list starts with the date chip, so bubble i sits at index i + 1 and the newest one
    // is at rows.size. Using rows.lastIndex stopped one row short — the newest message of a
    // send stayed below the fold.
    val lastListIndex = rows.size
    // Following is sticky: the list keeps itself at the newest row whenever content, the live
    // row or the viewport changes (a send opens or closes the keyboard, which resizes the
    // list) — until the user scrolls up to read, which turns following off.
    var followNewest by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        // Only a finished gesture may change the intent: the very first frame already has
        // content below the fold, so judging on the initial layout would disable following
        // before the user ever scrolled.
        snapshotFlow { listState.isScrollInProgress }
            .drop(1)
            .collect { scrolling -> if (!scrolling) followNewest = !listState.canScrollForward }
    }
    LaunchedEffect(lastListIndex, state.activeConversationId, state.streamingActive) {
        if (rows.isNotEmpty() && (followNewest || state.streamingActive)) {
            listState.scrollToItem(lastListIndex)
        }
    }
    LaunchedEffect(state.streamingText.length) {
        if (state.streamingText.isNotEmpty() && rows.isNotEmpty()) {
            listState.scrollToItem(lastListIndex)
        }
    }
    // The viewport watcher lives for the whole screen, so it must read the current index
    // instead of capturing the first composition's value — that capture scrolled one row short.
    val newestIndex by rememberUpdatedState(lastListIndex)
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.viewportSize }.collect {
            if (followNewest && newestIndex > 0) listState.scrollToItem(newestIndex)
        }
    }

    val status = statusLine(
        streamingActive = state.streamingActive,
        executionStatus = state.executionStatus,
        sandboxStatus = state.sandboxStatus,
        fallback = state.subtitle,
        connection = state.connection,
        loadingHistory = state.loadingHistory,
        restHealthy = state.restHealthy,
    )
    var activityOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
            ChatTopBar(
                title = state.conversations.firstOrNull { it.id == state.activeConversationId }?.title
                    ?: "Agentic AI",
                subtitle = status,
                onBack = onBack,
                onMore = onOpenSettings,
            )

            val banner = state.error ?: state.banner
            if (banner != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.dateChip)
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    BasicText(
                        text = banner,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(color = palette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp),
                    )
                    if (state.conversationGone) {
                        TextAction(label = stringResource(R.string.chat_banner_new_session), onClick = onStartFresh)
                    } else {
                        TextAction(label = stringResource(R.string.action_close), onClick = onDismissBanner)
                    }
                }
            }

            if (rows.isEmpty() && state.loadingHistory) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = stringResource(R.string.chat_loading_history),
                        style = TextStyle(color = palette.textSecondary, fontSize = 14.sp),
                    )
                }
            } else if (rows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                ) {
                    Column {
                        BasicText(
                            text = stringResource(R.string.chat_empty_title),
                            style = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = stringResource(R.string.chat_empty_body),
                            modifier = Modifier.padding(top = 8.dp),
                            style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        item(key = "date") { DateChip(text = transcriptDate(rows, state)) }
                        if (state.moreHistoryAvailable) {
                            item(key = "older") {
                                TextAction(
                                    label = stringResource(R.string.chat_load_older),
                                    onClick = onLoadOlder,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                        }
                        items(rows.size, key = { index -> keyOf(rows[index]) }) { index ->
                            when (val row = rows[index]) {
                                is ChatRow.Activities -> ActivityChip(
                                    label = row.messages.lastOrNull()?.text
                                        ?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.activity_fallback),
                                    count = row.messages.size,
                                    onClick = { activityOpen = true },
                                )
                                is ChatRow.Bubble -> MessageBubble(
                                    text = row.message.text,
                                    time = timeOf(row.message.timestampMs),
                                    mine = row.message.mine,
                                    state = if (row.message.mine) row.message.state else null,
                                    onClick = if (row.message.state == SendState.FAILED) {
                                        { onResend(row.message.id) }
                                    } else {
                                        null
                                    },
                                    onLongPress = { selectedMessage = row.message },
                                )
                            }
                        }
                    }
                    // Outside the lazy list on purpose: a list item is torn down together with its
                    // animation, so the live bubble would blink away instead of fading.
                    AgentLiveRow(
                        state = state,
                        // Once the agent has answered the last message there is nothing to announce.
                        // Hidden reasoning is not an answer, so it must not clear this flag.
                        awaitingReply = state.messages
                            .lastOrNull { it.kind != MessageKind.ACTIVITY && it.kind != MessageKind.THINKING }
                            ?.mine ?: state.sending,
                        // The chip already says the agent is working; a second indicator would
                        // repeat the bug where activity was announced twice.
                        suppressTyping = rows.lastOrNull() is ChatRow.Activities,
                    )
                }
            }

            ChatComposer(
                value = state.draft,
                onValueChange = onDraftChange,
                onSend = {
                    val text = state.draft.trim()
                    if (text.isNotEmpty()) {
                        onSend(text)
                        // Sending ends the typing session: leaving the field focused keeps the IME
                        // over the reply the user just asked for.
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                },
            )
        }

        if (activityOpen) {
            ActivityDialog(
                status = status,
                activities = rows.filterIsInstance<ChatRow.Activities>().flatMap { it.messages },
                onDismiss = { activityOpen = false },
            )
        }

        selectedMessage?.let { message ->
            MessageSelectSheet(
                text = message.text,
                onCopyAll = {
                    copy("Pesan disalin", message.text)
                    selectedMessage = null
                },
                onDismiss = { selectedMessage = null },
            )
        }

        hint?.let { message ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 92.dp)
                        .background(palette.dateChip, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    BasicText(
                        text = message,
                        style = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                    )
                }
            }
        }
    }
}

/**
 * The live "agent is working" bubble. Kept mounted and animated so it fades out slowly
 * when the final message lands, instead of blinking away and leaving a stale copy.
 */
@Composable
private fun AgentLiveRow(state: ChatUiState, awaitingReply: Boolean, suppressTyping: Boolean) {
    var lastStreamed by remember { mutableStateOf("") }
    if (state.streamingText.isNotBlank()) lastStreamed = state.streamingText
    // Streaming text keeps the old fade-out. The bare typing indicator only exists while the
    // agent still owes a reply, and disappears as soon as the answer lands. A trailing activity
    // chip already says the agent is working, so the typing bubble would be a second indicator.
    val visible = state.streamingText.isNotBlank() ||
        (!suppressTyping && awaitingReply && (state.streamingActive || state.sending))

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 150)),
        exit = fadeOut(animationSpec = tween(durationMillis = 320)) +
            shrinkVertically(animationSpec = tween(durationMillis = 320)),
    ) {
        if (lastStreamed.isNotBlank()) {
            StreamingBubble(text = lastStreamed)
        } else {
            TypingBubble()
        }
    }
}

private fun keyOf(row: ChatRow): String = row.key()

/** The recent tool calls, opened by tapping the activity chip. */
@Composable
private fun ActivityDialog(status: String, activities: List<ChatMessage>, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val recent = activities.takeLast(8).reversed()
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
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .background(palette.bubbleIn, RoundedCornerShape(18.dp))
                .padding(18.dp),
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
                modifier = Modifier.padding(top = 4.dp),
                style = TextStyle(color = palette.brand, fontSize = 13.sp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (recent.isEmpty()) {
                    BasicText(
                        text = stringResource(R.string.activity_dialog_empty),
                        style = TextStyle(
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                    )
                }
                recent.forEach { activity ->
                    BasicText(
                        text = stringResource(
                            R.string.activity_dialog_entry,
                            timeOf(activity.timestampMs),
                            activity.text,
                        ),
                        modifier = Modifier.padding(bottom = 8.dp),
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(
                    label = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

/**
 * Lets the reader take part of a message: the text is a read-only field with everything
 * preselected, so the selection handles are already there and the system copy action
 * copies exactly what is highlighted.
 */
@Composable
private fun MessageSelectSheet(text: String, onCopyAll: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    var value by remember(text) {
        mutableStateOf(TextFieldValue(text, selection = TextRange(0, text.length)))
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
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
        ) {
            BasicText(
                text = stringResource(R.string.chat_selection_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.chat_selection_body),
                modifier = Modifier.padding(top = 6.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .heightIn(max = 260.dp)
                    .background(palette.background, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    readOnly = true,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                    ),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(label = stringResource(R.string.action_copy_all), onClick = onCopyAll)
                TextAction(
                    label = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    color = palette.textSecondary,
                )
            }
        }
    }
}
