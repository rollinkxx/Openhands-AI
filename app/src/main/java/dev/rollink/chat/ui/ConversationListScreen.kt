package dev.rollink.chat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.rollink.chat.R
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.ConversationFilter
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.PulseState
import dev.rollink.chat.domain.RefreshSource
import dev.rollink.chat.domain.filterByConversationFilter
import dev.rollink.chat.domain.pulseBrief
import dev.rollink.chat.domain.pulseCounts
import dev.rollink.chat.domain.pulseState
import dev.rollink.chat.ui.components.RepoBadge
import dev.rollink.chat.ui.components.TextAction
import dev.rollink.chat.ui.components.TintedIcon
import dev.rollink.chat.ui.components.TopSearchBar
import dev.rollink.chat.ui.components.TypingDots
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm")
private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yy")

private fun rowTime(timestampMs: Long): String {
    if (timestampMs <= 0) return ""
    val at = Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault())
    return if (at.toLocalDate() == LocalDate.now()) TIME.format(at) else DATE.format(at)
}

/** The list filter, kept out of the screen so its arity stays readable. */
internal fun filterConversations(conversations: List<ConversationMeta>, query: String): List<ConversationMeta> {
    val needle = query.trim()
    if (needle.isEmpty()) return conversations
    return conversations.filter {
        it.title.contains(needle, ignoreCase = true) || it.preview.contains(needle, ignoreCase = true)
    }
}

/** WhatsApp-style conversation list. Each row is one server conversation. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
@Composable
fun ConversationListScreen(
    state: ChatUiState,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onDelete: (String) -> Unit,
    onDeleteMany: (Set<String>) -> Unit,
    onRename: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit = {},
    onSetPinned: (String, Boolean) -> Unit = { _, _ -> },
    onSetArchived: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    var pendingDelete by remember { mutableStateOf<ConversationMeta?>(null) }
    var pendingDeleteMany by remember { mutableStateOf<Set<String>?>(null) }
    var renaming by remember { mutableStateOf<ConversationMeta?>(null) }
    var actionsFor by remember { mutableStateOf<ConversationMeta?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var pulseFilter by remember { mutableStateOf(ConversationFilter.ALL) }
    var briefOpen by remember { mutableStateOf(false) }

    val existingIds = remember(state.conversations) {
        state.conversations.mapTo(linkedSetOf()) { it.id }
    }
    val matching = remember(state.conversations, query, showArchived) {
        filterConversations(state.conversations, query).filter { it.archived == showArchived }
    }
    val counts = remember(matching) { pulseCounts(matching) }
    val visible = remember(matching, pulseFilter) { filterByConversationFilter(matching, pulseFilter) }
    // One clock per list update: the row's "12 mnt" is read when the data changes, not on
    // every recomposition, so an unrelated toggle cannot make the list jump.
    val nowMs = remember(state.conversations) { System.currentTimeMillis() }
    LaunchedEffect(state.conversations) {
        if (showArchived && state.conversations.none { it.archived }) showArchived = false
    }
    LaunchedEffect(existingIds, selectionMode) {
        // A background refresh must not silently drop a selection or close the confirmation
        // dialog. Prune only after selection mode ends; the delete call reports stale ids.
        if (!selectionMode) {
            val pruned = selectedIds.intersect(existingIds)
            if (pruned != selectedIds) selectedIds = pruned
        }
        if (existingIds.isEmpty()) selectionMode = false
    }

    Box(modifier = modifier.fillMaxSize().background(palette.background)) {
        PullToRefreshBox(
            isRefreshing = state.listRefreshing && state.listRefreshSource == RefreshSource.MANUAL,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                if (state.listRefreshing && state.listRefreshSource == RefreshSource.MANUAL) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.TopCenter),
                        color = palette.brand,
                        trackColor = palette.divider,
                    )
                }
            },
        ) {
            Column(Modifier.fillMaxSize()) {
                ConversationListHeader(
                    selectionMode = selectionMode,
                    selectedIds = selectedIds,
                    onCancelSelection = {
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                    onDeleteSelected = {
                        if (selectedIds.isNotEmpty()) pendingDeleteMany = selectedIds
                    },
                    onToggleSearch = {
                        searchOpen = !searchOpen
                        if (!searchOpen) query = ""
                    },
                    onOpenSettings = onOpenSettings,
                )
                ConversationListBanner(state.error ?: state.banner ?: state.listSyncError)
                if (state.conversations.any { it.archived }) {
                    ConversationFilterBar(
                        showArchived = showArchived,
                        onShowArchived = { showArchived = it },
                    )
                }
                if (searchOpen) {
                    TopSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.list_search_hint),
                        matchCount = visible.size,
                        currentMatch = visible.size,
                        onClose = {
                            searchOpen = false
                            query = ""
                        },
                        tag = "list-search-bar",
                    )
                }
                if (state.conversations.isNotEmpty()) {
                    PulseFilterBar(
                        selected = pulseFilter,
                        counts = counts,
                        onSelect = { pulseFilter = it },
                    )
                }
                ConversationListBody(
                    state = state,
                    conversations = visible,
                    pulseConversations = matching,
                    pulseFilter = pulseFilter,
                    nowMs = nowMs,
                    showArchived = showArchived,
                    selectionMode = selectionMode,
                    selectedIds = selectedIds,
                    onOpen = { id ->
                        if (selectionMode) selectedIds = selectedIds.toggle(id) else onOpen(id)
                    },
                    onLongPress = { meta ->
                        if (selectionMode) selectedIds = selectedIds.toggle(meta.id) else actionsFor = meta
                    },
                    onTogglePin = { meta -> onSetPinned(meta.id, !meta.pinned) },
                    onToggleArchive = { meta -> onSetArchived(meta.id, !meta.archived) },
                    onClearFilter = { pulseFilter = ConversationFilter.ALL },
                    onOpenBrief = { briefOpen = true },
                )
            }
        }

        ConversationListFab(creating = state.creating, onNew = onNew)
    }

    ConversationActionsDialog(
        meta = actionsFor,
        onDismiss = { actionsFor = null },
        onSelect = { meta ->
            actionsFor = null
            selectionMode = true
            selectedIds = setOf(meta.id)
        },
        onRename = { meta ->
            actionsFor = null
            renaming = meta
        },
        onDelete = { meta ->
            actionsFor = null
            pendingDelete = meta
        },
        onTogglePin = { meta ->
            actionsFor = null
            onSetPinned(meta.id, !meta.pinned)
        },
        onToggleArchive = { meta ->
            actionsFor = null
            onSetArchived(meta.id, !meta.archived)
        },
        showDeleteAll = existingIds.size > 1,
        onDeleteAll = {
            actionsFor = null
            pendingDeleteMany = existingIds
        },
    )
    RenameConversationDialog(
        meta = renaming,
        onDismiss = { renaming = null },
        onConfirm = { meta, title ->
            renaming = null
            onRename(meta.id, title)
        },
    )
    DeleteConversationDialog(
        meta = pendingDelete,
        onDismiss = { pendingDelete = null },
        onConfirm = { meta ->
            pendingDelete = null
            onDelete(meta.id)
        },
    )
    DeleteManyConversationsDialog(
        ids = pendingDeleteMany,
        onDismiss = { pendingDeleteMany = null },
        onConfirm = { ids ->
            pendingDeleteMany = null
            selectionMode = false
            selectedIds = emptySet()
            onDeleteMany(ids)
        },
    )
    if (briefOpen) {
        PulseBriefSheet(
            brief = remember(matching) { pulseBrief(matching) },
            lastSyncAt = state.lastSyncAt,
            nowMs = nowMs,
            onOpen = { id ->
                briefOpen = false
                onOpen(id)
            },
            onFilter = { filter ->
                briefOpen = false
                pulseFilter = filter
            },
            onDismiss = { briefOpen = false },
        )
    }
}

@Composable
private fun BoxScope.ConversationListFab(creating: Boolean, onNew: () -> Unit) {
    val palette = LocalPalette.current
    val description = stringResource(if (creating) R.string.cd_new_chat_busy else R.string.cd_new_chat)
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(20.dp)
            .size(56.dp)
            .background(palette.brand.copy(alpha = if (creating) 0.65f else 1f), CircleShape)
            .clickable(enabled = !creating, role = Role.Button, onClick = onNew)
            .semantics { contentDescription = description }
            .testTag("new-chat-fab"),
        contentAlignment = Alignment.Center,
    ) {
        if (creating) {
            TypingDots(tint = palette.textOnBrand, tag = "new-chat-busy")
        } else {
            TintedIcon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = palette.textOnBrand,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ConversationListHeader(
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onCancelSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.brand)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            ListIconButton(
                drawableRes = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.cd_cancel_selection),
                onClick = onCancelSelection,
            )
            BasicText(
                text = if (selectedIds.isEmpty()) {
                    stringResource(R.string.list_select_prompt)
                } else {
                    pluralStringResource(R.plurals.list_selected_count, selectedIds.size, selectedIds.size)
                },
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                style = TextStyle(
                    color = palette.textOnBrand,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TopBarTextAction(
                label = stringResource(R.string.list_delete_selected),
                onClick = onDeleteSelected,
                enabled = selectedIds.isNotEmpty(),
                contentDescription = stringResource(R.string.cd_delete_selected),
            )
        } else {
            BrandLockup(modifier = Modifier.weight(1f).padding(start = 12.dp))
            // Multi-select lives on long-press; the header keeps only search and settings.
            ListIconButton(
                drawableRes = R.drawable.ic_search,
                contentDescription = stringResource(R.string.cd_search_conversations),
                onClick = onToggleSearch,
            )
            ListIconButton(
                drawableRes = R.drawable.ic_more_vert,
                contentDescription = stringResource(R.string.cd_more),
                onClick = onOpenSettings,
            )
        }
    }
}

@Composable
private fun BrandLockup(modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val appName = stringResource(R.string.app_name)
    Row(
        modifier = modifier.semantics { contentDescription = appName },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_brand_mark),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
        BasicText(
            text = stringResource(R.string.app_name),
            modifier = Modifier.padding(start = 9.dp),
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

/**
 * Final message first, then the live status, then the last known preview. A row never shows a
 * raw command: the detail stays in the activity sheet.
 */
@Composable
private fun previewLabel(preview: ListPreview): String = when (preview) {
    is ListPreview.Final -> preview.text.ifBlank { stringResource(R.string.list_preview_empty) }
    is ListPreview.Waiting -> stringResource(R.string.list_status_waiting)
    is ListPreview.Active -> if (preview.stale) {
        stringResource(R.string.list_status_last_active, elapsedLabel(preview.elapsed))
    } else {
        stringResource(R.string.list_status_active, activityLabel(preview.raw), elapsedLabel(preview.elapsed))
    }
}

@Composable
private fun ConversationListBanner(banner: String?) {
    if (banner == null) return
    val palette = LocalPalette.current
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
    }
}

@Suppress("LongParameterList")
@Composable
private fun ColumnScope.ConversationListBody(
    state: ChatUiState,
    conversations: List<ConversationMeta>,
    pulseConversations: List<ConversationMeta>,
    pulseFilter: ConversationFilter,
    nowMs: Long,
    showArchived: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onOpen: (String) -> Unit,
    onLongPress: (ConversationMeta) -> Unit,
    onTogglePin: (ConversationMeta) -> Unit,
    onToggleArchive: (ConversationMeta) -> Unit,
    onClearFilter: () -> Unit,
    onOpenBrief: () -> Unit,
) {
    val palette = LocalPalette.current
    if (state.conversations.isEmpty()) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(32.dp)) {
            BasicText(
                text = stringResource(R.string.list_empty_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.list_empty_body),
                modifier = Modifier.padding(top = 8.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
            )
        }
        return
    }
    if (conversations.isEmpty()) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(32.dp)) {
            BasicText(
                text = if (pulseFilter != ConversationFilter.ALL) {
                    stringResource(R.string.pulse_filter_empty)
                } else {
                    when {
                        showArchived -> stringResource(R.string.list_archived_empty)
                        state.conversations.any { it.archived } -> stringResource(R.string.list_active_empty)
                        else -> stringResource(R.string.list_search_empty)
                    }
                },
                style = TextStyle(color = palette.textSecondary, fontSize = 14.sp),
            )
            if (pulseFilter != ConversationFilter.ALL) {
                TextAction(
                    label = stringResource(R.string.pulse_filter_show_all),
                    onClick = onClearFilter,
                    modifier = Modifier.padding(top = 4.dp).testTag("pulse-filter-empty"),
                )
            }
        }
        return
    }
    val needsAttention = conversations.filter {
        pulseState(it) == PulseState.NEEDS_YOU || pulseState(it) == PulseState.ERROR
    }
    val needsAttentionIds = needsAttention.mapTo(HashSet()) { it.id }
    val others = conversations.filterNot { it.id in needsAttentionIds }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.Top,
    ) {
        item(key = "agent-pulse") {
            AgentPulseHeader(
                conversations = pulseConversations,
                lastSyncAt = state.lastSyncAt,
                nowMs = nowMs,
                onOpenBrief = onOpenBrief,
            )
        }
        if (pulseFilter == ConversationFilter.ALL && needsAttention.isNotEmpty()) {
            item(key = "pulse-needs-header") {
                PulseSectionHeader(
                    text = stringResource(R.string.pulse_section_needs_you),
                    tag = "pulse-section-needs-you",
                )
            }
            items(needsAttention, key = { "needs-${it.id}" }) { meta ->
                ConversationRowItem(
                    meta = meta,
                    nowMs = nowMs,
                    selected = meta.id == state.activeConversationId,
                    checked = meta.id in selectedIds,
                    selectionMode = selectionMode,
                    onOpen = { onOpen(meta.id) },
                    onLongPress = { onLongPress(meta) },
                    onTogglePin = { onTogglePin(meta) },
                    onToggleArchive = { onToggleArchive(meta) },
                )
            }
            item(key = "pulse-all-header") {
                PulseSectionHeader(
                    text = stringResource(R.string.pulse_section_all),
                    tag = "pulse-section-all",
                )
            }
        }
        val rows = if (pulseFilter == ConversationFilter.ALL) others else conversations
        items(rows, key = { it.id }) { meta ->
            ConversationRowItem(
                meta = meta,
                nowMs = nowMs,
                selected = meta.id == state.activeConversationId,
                checked = meta.id in selectedIds,
                selectionMode = selectionMode,
                onOpen = { onOpen(meta.id) },
                onLongPress = { onLongPress(meta) },
                onTogglePin = { onTogglePin(meta) },
                onToggleArchive = { onToggleArchive(meta) },
            )
        }
        item(key = "footer") {
            ConversationListFooter(lastSyncAt = state.lastSyncAt)
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun ConversationRowItem(
    meta: ConversationMeta,
    nowMs: Long,
    selected: Boolean,
    checked: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
) {
    val palette = LocalPalette.current
    Column {
        ConversationRow(
            meta = meta,
            nowMs = nowMs,
            selected = selected,
            checked = checked,
            selectionMode = selectionMode,
            onClick = onOpen,
            onLongClick = onLongPress,
            onTogglePin = onTogglePin,
            onToggleArchive = onToggleArchive,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 78.dp)
                .height(1.dp)
                .background(palette.divider)
                .testTag("conversation-divider"),
        )
    }
}

@Composable
private fun ConversationListFooter(lastSyncAt: Long) {
    val palette = LocalPalette.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (lastSyncAt > 0) {
            BasicText(
                text = stringResource(R.string.list_last_synced, rowTime(lastSyncAt)),
                style = TextStyle(color = palette.textSecondary, fontSize = 11.sp, lineHeight = 15.sp),
            )
        }
        BasicText(
            text = stringResource(R.string.list_quota_note),
            modifier = Modifier.padding(top = 4.dp),
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp, lineHeight = 15.sp),
        )
    }
}

@Composable
private fun ConversationActionsDialog(
    meta: ConversationMeta?,
    onDismiss: () -> Unit,
    onSelect: (ConversationMeta) -> Unit,
    onRename: (ConversationMeta) -> Unit,
    onDelete: (ConversationMeta) -> Unit,
    onTogglePin: (ConversationMeta) -> Unit = {},
    onToggleArchive: (ConversationMeta) -> Unit = {},
    showDeleteAll: Boolean = false,
    onDeleteAll: () -> Unit = {},
) {
    meta?.let {
        ConversationActions(
            title = it.title,
            onSelect = { onSelect(it) },
            onRename = { onRename(it) },
            onDelete = { onDelete(it) },
            pinned = it.pinned,
            archived = it.archived,
            onTogglePin = { onTogglePin(it) },
            onToggleArchive = { onToggleArchive(it) },
            showDeleteAll = showDeleteAll,
            onDeleteAll = onDeleteAll,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun RenameConversationDialog(
    meta: ConversationMeta?,
    onDismiss: () -> Unit,
    onConfirm: (ConversationMeta, String) -> Unit,
) {
    meta?.let {
        RenameDialog(
            current = it.title,
            onDismiss = onDismiss,
            onConfirm = { title -> onConfirm(it, title) },
        )
    }
}

@Composable
private fun DeleteConversationDialog(
    meta: ConversationMeta?,
    onDismiss: () -> Unit,
    onConfirm: (ConversationMeta) -> Unit,
) {
    meta?.let {
        ConfirmDeleteDialog(
            title = it.title,
            onDismiss = onDismiss,
            onConfirm = { onConfirm(it) },
        )
    }
}

@Composable
private fun DeleteManyConversationsDialog(ids: Set<String>?, onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit) {
    ids?.let {
        ConfirmDeleteManyDialog(
            count = it.size,
            onDismiss = onDismiss,
            onConfirm = { onConfirm(it) },
        )
    }
}

private fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id

@Composable
private fun TopBarTextAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(
                enabled = enabled,
                onClickLabel = contentDescription,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = palette.textOnBrand.copy(alpha = if (enabled) 1f else 0.4f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun ListIconButton(drawableRes: Int, contentDescription: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(
            painter = painterResource(drawableRes),
            contentDescription = null,
            tint = palette.textOnBrand,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ConversationFilterBar(showArchived: Boolean, onShowArchived: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.composer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction(
            label = stringResource(R.string.list_filter_active),
            onClick = { onShowArchived(false) },
            color = if (showArchived) palette.textSecondary else palette.brand,
        )
        TextAction(
            label = stringResource(R.string.list_filter_archived),
            onClick = { onShowArchived(true) },
            color = if (showArchived) palette.brand else palette.textSecondary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    meta: ConversationMeta,
    nowMs: Long,
    selected: Boolean,
    checked: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
) {
    val palette = LocalPalette.current
    val haptics = LocalHapticFeedback.current
    val preview = remember(meta, nowMs) { listPreview(meta, nowMs) }
    val pulse = remember(meta) { pulseState(meta) }
    val ring = pulseRingColor(pulse)
    val statusDescription = pulseAccessibilityLabel(pulse)
    val pinLabel = stringResource(if (meta.pinned) R.string.list_unpin else R.string.list_pin)
    val archiveLabel = stringResource(
        if (meta.archived) R.string.list_unarchive else R.string.list_archive_action,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selectionMode && checked) palette.dateChip else palette.background)
            .testTag("conversation-row-${meta.id}")
            .combinedClickable(
                onClickLabel = stringResource(R.string.cd_open_conversation),
                onLongClickLabel = stringResource(R.string.cd_select_conversation),
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics {
                this.selected = checked
                this.stateDescription = statusDescription
                customActions = listOf(
                    CustomAccessibilityAction(pinLabel) {
                        onTogglePin()
                        true
                    },
                    CustomAccessibilityAction(archiveLabel) {
                        onToggleArchive()
                        true
                    },
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationAvatar(
            initials = dev.rollink.chat.util.Initials.of(meta.title),
            color = conversationColor(meta.id),
            modifier = if (ring != null) Modifier.testTag("pulse-ring-${meta.id}") else Modifier,
            size = 46.dp,
            textSize = 16.sp,
            ringColor = ring,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ConversationRowTitle(meta = meta, selected = selected, pulse = pulse)
            ConversationRowPreview(
                preview = preview,
                repoProvider = meta.repoProvider,
                repoFullName = meta.repoFullName,
                repoBranch = meta.repoBranch,
                id = meta.id,
            )
        }
        if (selectionMode) {
            Spacer(Modifier.width(8.dp))
            SelectionCheck(checked = checked, id = meta.id)
        }
    }
}

@Composable
private fun ConversationRowTitle(meta: ConversationMeta, selected: Boolean, pulse: PulseState) {
    val palette = LocalPalette.current
    val unreadDescription = stringResource(R.string.cd_pulse_unread)
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = meta.title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (pulse == PulseState.NEEDS_YOU || pulse == PulseState.ERROR || pulse == PulseState.PAUSED) {
            PulseBadge(pulse, Modifier.padding(start = 6.dp))
        }
        if (meta.pinned) {
            TintedIcon(
                painter = painterResource(R.drawable.ic_pin),
                contentDescription = stringResource(R.string.cd_pinned),
                tint = palette.brand,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp).size(13.dp),
            )
        }
        if (meta.unread) {
            Box(
                modifier = Modifier
                    .padding(end = 5.dp)
                    .size(7.dp)
                    .background(palette.brand, CircleShape)
                    .testTag("pulse-unread-${meta.id}")
                    .semantics { contentDescription = unreadDescription },
            )
        }
        BasicText(
            text = rowTime(maxOf(meta.updatedAt, meta.lastReplyAt)),
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp),
        )
    }
}

@Composable
private fun ConversationRowPreview(
    preview: ListPreview,
    repoProvider: String?,
    repoFullName: String?,
    repoBranch: String?,
    id: String,
) {
    val palette = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        RepoBadge(
            provider = repoProvider,
            fullName = repoFullName,
            branch = repoBranch,
            modifier = Modifier.padding(end = 6.dp).testTag("repo-chip-$id"),
        )
        if (preview is ListPreview.Active) {
            Box(
                modifier = Modifier
                    .padding(end = 5.dp)
                    .size(6.dp)
                    .background(palette.brand, CircleShape)
                    .testTag("list-agent-active"),
            )
        }
        BasicText(
            text = previewLabel(preview),
            modifier = Modifier.padding(top = 2.dp),
            style = TextStyle(
                color = if (preview is ListPreview.Active) palette.brand else palette.textSecondary,
                fontSize = 13.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SelectionCheck(checked: Boolean, id: String) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (checked) palette.brand else palette.background)
            .border(1.5.dp, if (checked) palette.brand else palette.textSecondary, CircleShape)
            .testTag("conversation-check-$id"),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            TintedIcon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = palette.textOnBrand,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun ConversationActions(
    title: String,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    pinned: Boolean,
    archived: Boolean,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    showDeleteAll: Boolean,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim)
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(palette.bubbleIn, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(vertical = 12.dp),
        ) {
            BasicText(
                text = title,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ActionRow(label = stringResource(R.string.list_select), onClick = onSelect)
            ActionRow(
                label = stringResource(if (pinned) R.string.list_unpin else R.string.list_pin),
                onClick = onTogglePin,
            )
            ActionRow(
                label = stringResource(if (archived) R.string.list_unarchive else R.string.list_archive_action),
                onClick = onToggleArchive,
            )
            ActionRow(label = stringResource(R.string.list_rename), onClick = onRename)
            ActionRow(label = stringResource(R.string.list_delete), onClick = onDelete, danger = true)
            if (showDeleteAll) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .height(1.dp)
                        .background(palette.divider),
                )
                ActionRow(
                    label = stringResource(R.string.list_delete_all),
                    onClick = onDeleteAll,
                    danger = true,
                )
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit, danger: Boolean = false) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (danger) palette.danger else palette.textPrimary,
                fontSize = 15.sp,
            ),
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val palette = LocalPalette.current
    var value by remember(current) { mutableStateOf(current) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim)
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(palette.bubbleIn, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
        ) {
            BasicText(
                text = stringResource(R.string.list_rename),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .background(palette.background, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { if (it.length <= 60) value = it.replace('\n', ' ') },
                    modifier = Modifier.fillMaxWidth().testTag("rename-input"),
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(palette.brand),
                    singleLine = true,
                    decorationBox = { inner ->
                        Box {
                            if (value.isEmpty()) {
                                BasicText(
                                    text = stringResource(R.string.list_rename_field),
                                    style = TextStyle(color = palette.textSecondary, fontSize = 15.sp),
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(label = stringResource(R.string.action_cancel), onClick = onDismiss)
                Spacer(Modifier.width(16.dp))
                TextAction(label = stringResource(R.string.action_save), onClick = { onConfirm(value) })
            }
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            BasicText(
                text = stringResource(R.string.list_delete_title),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.list_delete_body, title),
                modifier = Modifier.padding(top = 8.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(label = stringResource(R.string.action_cancel), onClick = onDismiss)
                Spacer(Modifier.width(16.dp))
                TextAction(label = stringResource(R.string.action_delete), onClick = onConfirm)
            }
        }
    }
}

@Composable
private fun ConfirmDeleteManyDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.composer, RoundedCornerShape(16.dp))
                .padding(20.dp),
        ) {
            BasicText(
                text = stringResource(R.string.list_delete_many_title, count),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = stringResource(R.string.list_delete_many_body),
                modifier = Modifier.padding(top = 8.dp),
                style = TextStyle(color = palette.textSecondary, fontSize = 13.sp, lineHeight = 18.sp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextAction(label = stringResource(R.string.action_cancel), onClick = onDismiss)
                Spacer(Modifier.width(16.dp))
                TextAction(
                    label = stringResource(R.string.list_delete_many_confirm),
                    onClick = onConfirm,
                    color = palette.danger,
                )
            }
        }
    }
}
