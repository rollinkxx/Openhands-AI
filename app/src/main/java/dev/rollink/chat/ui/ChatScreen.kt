package dev.rollink.chat.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.data.AttachmentReader
import dev.rollink.chat.data.ImageAuth
import dev.rollink.chat.domain.AgentRunPhase
import dev.rollink.chat.domain.AttachmentRules
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.EchoRules
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.domain.statusLine
import dev.rollink.chat.ui.components.ActivityChip
import dev.rollink.chat.ui.components.ActivitySheet
import dev.rollink.chat.ui.components.AgentProgressPanel
import dev.rollink.chat.ui.components.ChatComposer
import dev.rollink.chat.ui.components.ChatHeaderState
import dev.rollink.chat.ui.components.ChatTopBar
import dev.rollink.chat.ui.components.ContextWindowDialog
import dev.rollink.chat.ui.components.DateChip
import dev.rollink.chat.ui.components.ImageViewerDialog
import dev.rollink.chat.ui.components.MessageBubble
import dev.rollink.chat.ui.components.MessageBubbleActions
import dev.rollink.chat.ui.components.MessageSearch
import dev.rollink.chat.ui.components.OutboxPanel
import dev.rollink.chat.ui.components.RateLimitPanel
import dev.rollink.chat.ui.components.SearchNav
import dev.rollink.chat.ui.components.StreamingBubble
import dev.rollink.chat.ui.components.TaskListCard
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.ui.components.ThinkingBubble
import dev.rollink.chat.ui.components.ThinkingDialog
import dev.rollink.chat.ui.components.TintedIcon
import dev.rollink.chat.ui.components.TopSearchBar
import dev.rollink.chat.ui.components.UploadPanel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface ChatRow {
    data class Bubble(val message: ChatMessage) : ChatRow

    /** Consecutive tool calls, drawn as one chip that opens the full list when tapped. */
    data class Activities(val messages: List<ChatMessage>) : ChatRow

    /** Agent reasoning. Kept separate from bubbles so it can be collapsed independently. */
    data class Thinking(val messages: List<ChatMessage>) : ChatRow

    /** The newest task_tracker plan; older snapshots stay in storage but are not repeated. */
    data class Tasks(val message: ChatMessage) : ChatRow
}

internal fun ChatRow.chatMessage(): ChatMessage = when (this) {
    is ChatRow.Bubble -> message
    is ChatRow.Activities -> messages.first()
    is ChatRow.Thinking -> messages.first()
    is ChatRow.Tasks -> message
}

internal fun ChatRow.key(): String = when (this) {
    is ChatRow.Bubble -> message.id
    is ChatRow.Activities -> "activities-${messages.first().id}"
    is ChatRow.Thinking -> "thinking-${messages.first().id}"
    is ChatRow.Tasks -> "tasks-${message.id}"
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm")

private fun timeOf(timestampMs: Long): String =
    TIME_FORMAT.format(Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()))

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.getDefault())

internal fun dayOf(timestampMs: Long): LocalDate =
    Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).toLocalDate()

/**
 * The transcript is not only today: history opened from the server can be weeks old, so each
 * day gets its own separator instead of one chip that only described the oldest bubble.
 */
internal fun dayLabel(
    day: LocalDate,
    today: LocalDate,
    todayLabel: String = "HARI INI",
    yesterdayLabel: String = "KEMARIN",
): String = when (day) {
    today -> todayLabel
    today.minusDays(1) -> yesterdayLabel
    else -> DAY_FORMAT.format(day)
}

/** A day separator before the first row of that day, or the row itself. */
internal sealed interface ChatEntry {
    data class Day(val day: LocalDate, val label: String) : ChatEntry

    data class Row(val row: ChatRow) : ChatEntry
}

internal fun chatEntries(
    rows: List<ChatRow>,
    today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
    todayLabel: String = "HARI INI",
    yesterdayLabel: String = "KEMARIN",
): List<ChatEntry> {
    val entries = ArrayList<ChatEntry>(rows.size + 2)
    var previousDay: LocalDate? = null
    rows.forEach { row ->
        val day = dayOf(row.chatMessage().timestampMs)
        if (day != previousDay) {
            previousDay = day
            entries += ChatEntry.Day(day, dayLabel(day, today, todayLabel, yesterdayLabel))
        }
        entries += ChatEntry.Row(row)
    }
    return entries
}

/**
 * Index of the first row the reader has not seen yet, or -1 while they follow the newest row.
 * A divider that ignores "mine" would mark the user's own send as new.
 */
internal fun unreadDividerIndex(entries: List<ChatEntry>, anchorTs: Long, following: Boolean): Int {
    if (following || anchorTs <= 0L) return -1
    return entries.indexOfFirst { entry ->
        entry is ChatEntry.Row &&
            !entry.row.chatMessage().mine &&
            entry.row.chatMessage().timestampMs > anchorTs
    }
}

private fun entryKey(entry: ChatEntry): String = when (entry) {
    is ChatEntry.Day -> "day-${entry.day}"
    // The prefix keeps a message id from ever colliding with the static "older"/"streaming" keys.
    is ChatEntry.Row -> "row-${entry.row.key()}"
}

/** One content type per row shape so the lazy list never reuses a slot for a different layout. */
internal fun entryContentType(entry: ChatEntry): String = when (entry) {
    is ChatEntry.Day -> "day"
    is ChatEntry.Row -> when (entry.row) {
        is ChatRow.Activities -> "activity"
        is ChatRow.Thinking -> "thinking"
        is ChatRow.Tasks -> "tasks"
        is ChatRow.Bubble -> "bubble"
    }
}

/**
 * Same rule as the repository, so the screen cannot hide a message the store kept.
 * It reads only the message list: streaming text and composer state must never rebuild rows.
 */
internal fun buildRows(messages: List<ChatMessage>): List<ChatRow> {
    val echoed = EchoRules.staleLocalCopies(messages).mapTo(HashSet()) { it.id }
    val rows = ArrayList<ChatRow>()
    val activityRun = ArrayList<ChatMessage>()
    val thinkingRun = ArrayList<ChatMessage>()
    val latestTasks = messages.lastOrNull { it.kind == MessageKind.TASKS }?.id

    fun flushActivities() {
        if (activityRun.isNotEmpty()) {
            rows += ChatRow.Activities(activityRun.toList())
            activityRun.clear()
        }
    }

    fun flushThinking() {
        if (thinkingRun.isNotEmpty()) {
            rows += ChatRow.Thinking(thinkingRun.toList())
            thinkingRun.clear()
        }
    }

    messages.forEach { message ->
        if (message.id in echoed) return@forEach
        when (message.kind) {
            MessageKind.THINKING -> {
                flushActivities()
                thinkingRun += message
            }
            MessageKind.ACTIVITY -> {
                flushThinking()
                activityRun += message
            }
            MessageKind.TASKS -> {
                flushActivities()
                flushThinking()
                if (message.id == latestTasks) rows += ChatRow.Tasks(message)
            }
            else -> {
                flushActivities()
                flushThinking()
                rows += ChatRow.Bubble(message)
            }
        }
    }
    flushActivities()
    flushThinking()
    return rows
}

/** The first visible index that still counts as "the top" for automatic history loading. */
private const val AUTO_LOAD_TOP_INDEX = 1

// A Compose screen is one declarative tree: splitting it only moves the branches around.
@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
@Composable
fun ChatScreen(
    state: ChatUiState,
    onSend: (String) -> Unit,
    onSendAttachments: (String, List<OutgoingAttachment>) -> Unit = { _, _ -> },
    onDraftChange: (String) -> Unit,
    onResend: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onStartFresh: () -> Unit,
    onBack: () -> Unit,
    onLoadOlder: () -> Unit = {},
    onPauseAgent: () -> Unit = {},
    onResumeAgent: () -> Unit = {},
    onDeleteMessage: (String) -> Boolean = { false },
    onCancelUpload: () -> Unit = {},
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val palette = LocalPalette.current
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var contextOpen by remember { mutableStateOf(false) }
    var imageViewer by remember { mutableStateOf<String?>(null) }
    var thinkingText by remember { mutableStateOf<String?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchIndex by remember { mutableIntStateOf(0) }
    var attachments by remember { mutableStateOf<List<OutgoingAttachment>>(emptyList()) }
    var attachmentBusy by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val attachmentScope = rememberCoroutineScope()

    fun addPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        attachmentBusy = true
        attachmentError = null
        attachmentScope.launch {
            val loaded = mutableListOf<OutgoingAttachment>()
            var failed = false
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    AttachmentReader.read(context, uri)
                        .onSuccess { loaded += it }
                        .onFailure { failed = true }
                }
            }
            if (failed) attachmentError = context.getString(R.string.attach_error)
            val merged = attachments + loaded
            if (!AttachmentRules.withinLimits(merged.size, merged.sumOf { it.size.toLong() })) {
                attachmentError = context.getString(R.string.attach_limit)
            } else {
                attachments = merged
            }
            attachmentBusy = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(AttachmentRules.MAX_ATTACHMENTS),
    ) { uris -> addPicked(uris) }
    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris -> addPicked(uris) }
    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> addPicked(uris) }
    val photoPickerAvailable = remember(context) {
        ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
    }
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
    // Keyed on the messages only: a streaming token must not rebuild every row and entry.
    val rows = remember(state.messages) { buildRows(state.messages) }
    val todayLabel = stringResource(R.string.chat_day_today)
    val yesterdayLabel = stringResource(R.string.chat_day_yesterday)
    val entries = remember(rows, todayLabel, yesterdayLabel) {
        chatEntries(rows, todayLabel = todayLabel, yesterdayLabel = yesterdayLabel)
    }
    val thinkingCopied = stringResource(R.string.thinking_copied)
    val activityCopied = stringResource(R.string.activity_sheet_copied)
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler { onBack() }
    // Opening the chat (including from a notification tap) must not pop the keyboard.
    LaunchedEffect(Unit) { keyboard?.hide() }

    // Instant, never animated: an animation is interrupted by the next history page and
    // leaves the list stranded mid-conversation, so opening a chat must land on the last row.
    // The list starts with an optional "older" row, then the transcript with one date
    // separator per day, then the optional streaming row.
    val streaming = state.streamingText.isNotBlank()
    val olderOffset = if (state.moreHistoryAvailable) 1 else 0
    val lastListIndex = olderOffset + (entries.size - 1) + (if (streaming) 1 else 0)
    // Following is sticky: the list keeps itself at the newest row whenever content or the
    // viewport changes (a send opens or closes the keyboard, which resizes the list) — until
    // the user scrolls up to read, which turns following off. Streaming must never yank a
    // reader back to the bottom on every token.
    var followNewest by remember { mutableStateOf(true) }
    var unreadWhileAway by remember(state.activeConversationId) { mutableIntStateOf(0) }
    var unreadAnchor by remember(state.activeConversationId) { mutableStateOf(0L) }
    LaunchedEffect(followNewest, state.activeConversationId) {
        if (followNewest) {
            unreadAnchor = 0L
            unreadWhileAway = 0
        } else if (unreadAnchor == 0L) {
            unreadAnchor = state.messages.lastOrNull()?.timestampMs ?: 0L
        }
    }
    LaunchedEffect(state.messages.size, followNewest) {
        if (!followNewest) {
            unreadWhileAway = state.messages.count {
                it.kind == MessageKind.TEXT && !it.mine && it.timestampMs > unreadAnchor
            }
        }
    }
    LaunchedEffect(state.activeConversationId) {
        // A new conversation always opens at its newest message, even if the previous one
        // was left scrolled up.
        followNewest = true
    }
    LaunchedEffect(listState) {
        // Only a finished gesture may change the intent: the very first frame already has
        // content below the fold, so judging on the initial layout would disable following
        // before the user ever scrolled.
        snapshotFlow { listState.isScrollInProgress }
            .drop(1)
            .collect { scrolling -> if (!scrolling) followNewest = !listState.canScrollForward }
    }
    LaunchedEffect(lastListIndex, state.activeConversationId) {
        if (rows.isNotEmpty() && followNewest) {
            listState.scrollToItem(lastListIndex)
        }
    }
    // Streaming only nudges the list when the growing bubble has slipped below the fold.
    // Scrolling on every token fought the text layout and made the transcript blink.
    LaunchedEffect(state.streamingText.length) {
        if (!streaming || rows.isEmpty() || !followNewest) return@LaunchedEffect
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()
        val newestHidden = lastVisible == null ||
            lastVisible.index < info.totalItemsCount - 1 ||
            lastVisible.offset + lastVisible.size > info.viewportEndOffset
        if (newestHidden) listState.scrollToItem(lastListIndex)
    }
    // The viewport watcher lives for the whole screen, so it must read the current index
    // instead of capturing the first composition's value — that capture scrolled one row short.
    val newestIndex by rememberUpdatedState(lastListIndex)
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.viewportSize }.collect {
            if (followNewest && newestIndex > 0) listState.scrollToItem(newestIndex)
        }
    }

    val searchNeedle = searchQuery.trim()
    val searchMatches = remember(state.messages, searchNeedle) {
        if (searchNeedle.isEmpty()) {
            emptyList()
        } else {
            state.messages.filter { it.text.contains(searchNeedle, ignoreCase = true) }
        }
    }

    // Search reuses the transcript's own entry indices, so a match is scrolled to the exact
    // row the reader is looking for instead of to a rebuilt copy of the list.
    fun jumpToMatch(index: Int) {
        val message = searchMatches.getOrNull(index) ?: return
        val entryIndex = entries.indexOfFirst {
            it is ChatEntry.Row && it.row.chatMessage().id == message.id
        }
        if (entryIndex < 0) return
        followNewest = false
        attachmentScope.launch { listState.scrollToItem(olderOffset + entryIndex) }
    }

    fun stepMatch(delta: Int) {
        if (searchMatches.isEmpty()) return
        val size = searchMatches.size
        val next = ((searchIndex + delta) % size + size) % size
        searchIndex = next
        jumpToMatch(next)
    }

    LaunchedEffect(searchNeedle) {
        searchIndex = 0
        if (searchNeedle.isNotEmpty()) jumpToMatch(0)
    }

    // Reaching the top loads one more page. The request is armed only after the list has been
    // scrolled away from the top and stays disarmed until the page arrives (the message count
    // changes), so a slow page cannot be requested twice by a reader who keeps bouncing.
    var olderArmed by remember(state.activeConversationId) { mutableStateOf(false) }
    var olderPendingAt by remember(state.activeConversationId) { mutableIntStateOf(-1) }
    val latestState by rememberUpdatedState(state)
    val requestOlder by rememberUpdatedState(onLoadOlder)
    LaunchedEffect(state.messages.size) {
        if (olderPendingAt >= 0 && olderPendingAt != state.messages.size) olderPendingAt = -1
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
            if (index > AUTO_LOAD_TOP_INDEX) {
                olderArmed = true
            } else if (olderArmed && olderPendingAt < 0 && latestState.moreHistoryAvailable) {
                olderArmed = false
                olderPendingAt = latestState.messages.size
                requestOlder()
            }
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
    val activeMeta = state.conversations.firstOrNull { it.id == state.activeConversationId }
    val awaitingReply = state.messages
        .lastOrNull { it.kind != MessageKind.ACTIVITY && it.kind != MessageKind.THINKING }
        ?.mine ?: state.sending
    val agentWorking = awaitingReply && state.streamingActive
    val suppressTyping = rows.lastOrNull() is ChatRow.Activities
    val showTyping = !suppressTyping && agentWorking
    val showActivityTyping = suppressTyping && agentWorking
    val agentPaused = state.executionStatus == "paused"
    val agentRunning = !agentPaused && (state.executionStatus == "running" || state.streamingActive)

    // Highlighting only exists while the bar is open: a closed search leaves no trace behind.
    val activeHighlight = if (searchOpen && searchNeedle.isNotEmpty()) searchNeedle else null
    val activeMatchId = if (searchOpen) searchMatches.getOrNull(searchIndex)?.id else null
    // The divider shares the FAB badge's anchor, so the badge count and the divider can never
    // disagree about what "new" means.
    val dividerIndex = remember(entries, unreadAnchor, followNewest) {
        unreadDividerIndex(entries, unreadAnchor, followNewest)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
            ChatTopBar(
                header = ChatHeaderState(
                    title = activeMeta?.title ?: stringResource(R.string.app_name),
                    subtitle = status,
                    conversationId = state.activeConversationId.orEmpty(),
                    contextWindow = state.contextWindow,
                    perTurnToken = state.perTurnToken,
                    agentRunning = agentRunning,
                    agentPaused = agentPaused,
                    agentActionBusy = state.agentActionBusy,
                    showTyping = showTyping,
                    connection = state.connection,
                    restHealthy = state.restHealthy,
                    repoProvider = activeMeta?.repoProvider,
                    repoFullName = activeMeta?.repoFullName,
                    repoBranch = activeMeta?.repoBranch,
                ),
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onPauseAgent = onPauseAgent,
                onResumeAgent = onResumeAgent,
                onContextClick = { contextOpen = true },
                onSearch = {
                    searchQuery = ""
                    searchIndex = 0
                    searchOpen = true
                },
            )

            if (searchOpen) {
                TopSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.chat_search_hint),
                    matchCount = searchMatches.size,
                    currentMatch = if (searchMatches.isEmpty()) 0 else searchIndex + 1,
                    onClose = {
                        searchOpen = false
                        searchQuery = ""
                        keyboard?.hide()
                    },
                    nav = SearchNav(onPrevious = { stepMatch(-1) }, onNext = { stepMatch(1) }),
                    tag = "chat-search-bar",
                )
            }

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

            state.agentProgress?.let { progress ->
                if (progress.active || progress.phase == AgentRunPhase.FAILED) {
                    AgentProgressPanel(progress)
                }
            }
            state.upload?.let { upload -> UploadPanel(upload, onCancel = onCancelUpload) }
            state.rateLimit?.let { rateLimit -> RateLimitPanel(rateLimit) }
            OutboxPanel(state.outboxPending)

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
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        if (state.moreHistoryAvailable) {
                            item(key = "older", contentType = "older") {
                                TextAction(
                                    label = stringResource(R.string.chat_load_older),
                                    onClick = onLoadOlder,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                        }
                        items(
                            count = entries.size,
                            key = { index -> entryKey(entries[index]) },
                            contentType = { index -> entryContentType(entries[index]) },
                        ) { index ->
                            // The divider shares the row's own slot, so the lazy indices that the
                            // scroll targets and the paging logic rely on stay unchanged.
                            Column {
                                if (index == dividerIndex) {
                                    UnreadDivider(modifier = Modifier.testTag("unread-divider"))
                                }
                                when (val entry = entries[index]) {
                                    is ChatEntry.Day -> DateChip(
                                        text = entry.label,
                                        modifier = Modifier.testTag("date-separator"),
                                    )
                                    is ChatEntry.Row -> {
                                        val row = entry.row
                                        when (row) {
                                            is ChatRow.Activities -> ActivityChip(
                                                label = row.messages.lastOrNull()?.text
                                                    ?.takeIf { it.isNotBlank() }
                                                    ?: stringResource(R.string.activity_fallback),
                                                count = row.messages.size,
                                                onClick = { activityOpen = true },
                                                busy = showActivityTyping && index == entries.lastIndex,
                                            )
                                            is ChatRow.Thinking -> ThinkingBubble(
                                                steps = row.messages.size,
                                                onClick = {
                                                    thinkingText = row.messages.joinToString("\n\n") { it.text }
                                                },
                                            )
                                            is ChatRow.Tasks -> TaskListCard(tasks = row.message.tasks)
                                            is ChatRow.Bubble -> MessageBubble(
                                                text = row.message.text,
                                                time = timeOf(row.message.timestampMs),
                                                mine = row.message.mine,
                                                state = if (row.message.mine) row.message.state else null,
                                                images = row.message.images,
                                                imageAuth = ImageAuth(state.imageBaseUrl, state.imageSessionKey),
                                                actions = MessageBubbleActions(
                                                    onClick = if (row.message.state == SendState.FAILED) {
                                                        { onResend(row.message.id) }
                                                    } else {
                                                        null
                                                    },
                                                    onLongPress = { selectedMessage = row.message },
                                                    onImageClick = { imageViewer = it },
                                                ),
                                                search = activeHighlight?.let { query ->
                                                    MessageSearch(query, activeMatchId == row.message.id)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (streaming) {
                            item(key = "streaming", contentType = "streaming") {
                                StreamingBubble(text = state.streamingText)
                            }
                        }
                    }
                    if (!followNewest && rows.isNotEmpty()) {
                        ScrollToBottomButton(
                            unread = unreadWhileAway,
                            streaming = state.streamingActive,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 12.dp),
                            onClick = {
                                followNewest = true
                                unreadWhileAway = 0
                                unreadAnchor = 0L
                                attachmentScope.launch {
                                    if (lastListIndex - listState.firstVisibleItemIndex > 20) {
                                        listState.scrollToItem(lastListIndex)
                                    } else {
                                        listState.animateScrollToItem(lastListIndex)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            ChatComposer(
                value = state.draft,
                sending = state.sending,
                attachments = attachments,
                attachmentBusy = attachmentBusy,
                attachmentError = attachmentError,
                onValueChange = onDraftChange,
                onAttach = { documentPicker.launch(arrayOf(AttachmentRules.DOCUMENT_MIME)) },
                onAttachImages = {
                    if (photoPickerAvailable) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    } else {
                        // Pre-photo-picker devices get the gallery via ACTION_GET_CONTENT.
                        galleryPicker.launch(AttachmentRules.IMAGE_MIME)
                    }
                },
                onRemoveAttachment = { index ->
                    attachments = attachments.filterIndexed { i, _ -> i != index }
                },
                onSend = {
                    val text = state.draft.trim()
                    if (text.isNotEmpty() || attachments.isNotEmpty()) {
                        followNewest = true
                        if (attachments.isEmpty()) onSend(text) else onSendAttachments(text, attachments)
                        attachments = emptyList()
                        attachmentError = null
                        // Sending ends the typing session: leaving the field focused keeps the IME
                        // over the reply the user just asked for.
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                },
            )
        }

        if (activityOpen) {
            ActivitySheet(
                status = status,
                activities = rows.filterIsInstance<ChatRow.Activities>().flatMap { it.messages },
                onCopy = { copy(activityCopied, it) },
                onDismiss = { activityOpen = false },
            )
        }

        thinkingText?.let { text ->
            ThinkingDialog(
                text = text,
                onCopy = { copy(thinkingCopied, it) },
                onDismiss = { thinkingText = null },
            )
        }

        selectedMessage?.let { message ->
            MessageSelectSheet(
                text = message.text,
                canDelete = message.state != SendState.SENT,
                onDelete = {
                    if (onDeleteMessage(message.id)) {
                        selectedMessage = null
                    } else {
                        hint = context.getString(R.string.chat_delete_message_failed)
                    }
                },
                onCopyAll = {
                    copy("Pesan disalin", message.text)
                    selectedMessage = null
                },
                onShare = {
                    shareText(context, message.text)
                    selectedMessage = null
                },
                onQuote = {
                    val quoted = message.text.lineSequence().joinToString("\n") { "> $it" }
                    onDraftChange(quoted + "\n")
                    selectedMessage = null
                },
                onDismiss = { selectedMessage = null },
            )
        }

        if (contextOpen) {
            ContextWindowDialog(
                contextWindow = state.contextWindow,
                perTurnToken = state.perTurnToken,
                onDismiss = { contextOpen = false },
            )
        }

        imageViewer?.let { image ->
            ImageViewerDialog(
                image = image,
                imageAuth = ImageAuth(state.imageBaseUrl, state.imageSessionKey),
                onDismiss = { imageViewer = null },
            )
        }

        // A toast-sized hint must not be a full-screen sibling: an invisible overlay over the
        // transcript swallows every scroll gesture after the agent finishes.
        hint?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp)
                    .background(palette.dateChip, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                    .testTag("chat-hint"),
            ) {
                BasicText(
                    text = message,
                    style = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                )
            }
        }
    }
}

/**
 * WhatsApp-style "new messages" marker. It is drawn inside the first unread row's slot so the
 * lazy list keeps stable indices for scroll targets and paging.
 */
@Composable
private fun UnreadDivider(modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(palette.brand.copy(alpha = 0.45f)),
        )
        BasicText(
            text = stringResource(R.string.chat_unread_divider),
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .background(palette.dateChip, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            style = TextStyle(color = palette.brand, fontSize = 11.sp, fontWeight = FontWeight.Medium),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(palette.brand.copy(alpha = 0.45f)),
        )
    }
}

@Composable
private fun ScrollToBottomButton(unread: Int, streaming: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("scroll-to-bottom"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .shadow(3.dp, CircleShape)
                .background(palette.brand, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(
                painter = painterResource(R.drawable.ic_arrow_down),
                contentDescription = if (unread > 0) {
                    stringResource(R.string.chat_scroll_to_bottom_unread, unread)
                } else {
                    stringResource(R.string.chat_scroll_to_bottom)
                },
                tint = palette.textOnBrand,
                modifier = Modifier.size(20.dp),
            )
            if (unread > 0 || streaming) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                        .background(palette.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = if (unread > 0) (if (unread > 9) "9+" else unread.toString()) else "•",
                        style = TextStyle(
                            color = palette.brand,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

private fun shareText(context: android.content.Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share)))
}

/**
 * Lets the reader copy a message without turning it into an editable field. The text is
 * still selectable, but the sheet reads as a message preview with explicit actions.
 */
@Composable
private fun MessageSelectSheet(
    text: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onCopyAll: () -> Unit,
    onShare: () -> Unit,
    onQuote: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalPalette.current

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
                SelectionContainer(modifier = Modifier.testTag("message-copy-preview")) {
                    BasicText(
                        text = text,
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                        ),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                if (canDelete) {
                    TextAction(
                        label = stringResource(R.string.chat_delete_message),
                        onClick = onDelete,
                        color = palette.danger,
                    )
                }
                TextAction(label = stringResource(R.string.action_quote), onClick = onQuote)
                TextAction(label = stringResource(R.string.action_share), onClick = onShare)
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
