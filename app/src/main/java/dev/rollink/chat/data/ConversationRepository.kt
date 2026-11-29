package dev.rollink.chat.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Base64
import dev.rollink.chat.R
import dev.rollink.chat.domain.AgentProgress
import dev.rollink.chat.domain.AgentRun
import dev.rollink.chat.domain.AgentRunPhase
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.ChatUiState
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.EchoRules
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.RefreshSource
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.domain.SendState
import dev.rollink.chat.domain.UploadProgress
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Owns the account's conversations. All of them run on one sandbox (the first start
 * creates it, later starts pass `sandbox_id`), but each conversation keeps its own
 * server-side memory, event log and sync cursor.
 */
class ConversationRepository(
    context: Context,
    private val api: ApiClient,
    private val tokens: TokenStore,
    private val socket: SessionSocket,
    private val isAppForeground: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pulseIntervalMs: Long = PULSE_INTERVAL_MS,
    private val pulseBackgroundMs: Long = PULSE_BACKGROUND_MS,
    inboundCapacity: Int = INBOUND_CAPACITY,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memoryLock = Mutex()

    /** Latest switch position the user asked for; a single worker drains it in order. */
    @Volatile
    private var memoryTarget: Boolean? = null
    private val sendMutex = Mutex()
    private val outboxLock = Mutex()

    /** Durable pending-send log; created once a profile exists. */
    private var outbox: OutboxStore? = null
    private var outboxFlushJob: Job? = null
    private var outboxRetryJob: Job? = null
    private val uploadCancelled = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Set false only when the platform reports no network; never inferred from one failure. */
    @Volatile
    private var networkAvailable = true
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    /** Attachments stay in memory only; they are needed again if the user retries a failure. */
    private val outgoingAttachments =
        java.util.concurrent.ConcurrentHashMap<String, List<OutgoingAttachment>>()
    private val outgoingText = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Held from the moment a send is accepted until its delivery finished. */
    private val sendGate = java.util.concurrent.atomic.AtomicBoolean(false)
    private val activateMutex = Mutex()
    private val activationGeneration = java.util.concurrent.atomic.AtomicInteger(0)

    /** Fences a late history load so it cannot reopen the chat after the user went back. */
    private val screenRequest = java.util.concurrent.atomic.AtomicInteger(0)
    private val inbound = Channel<Inbound>(inboundCapacity)
    private val inboundDropped = java.util.concurrent.atomic.AtomicInteger(0)
    private val syncRequests = java.util.concurrent.atomic.AtomicInteger(0)

    /** A socket frame plus the conversation that produced it: frames outlive a switch. */
    internal data class Inbound(val conversationId: String, val frame: JsonObject)
    private val consumerStarted = Channel<Unit>(Channel.CONFLATED)

    /** Visible for tests: overflow drops and catch-up requests, without touching the buffer. */
    internal val inboundDroppedCount: Int get() = inboundDropped.get()
    internal val syncRequestCount: Int get() = syncRequests.get()

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    val agentReplies = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 8)

    @Volatile
    private var profile: TokenStore.Profile? = null
    private var eventStore: EventStore? = null
    private var activeMeta: ConversationMeta? = null
    private var conversation: AppConversation? = null
    private var lastSeq: Long = 0
    private var lastServerTs: Long = 0

    /** Highest server `updated_at` seen by the list, used as the incremental pulse cursor. */
    private var pulseCursor: Long = 0

    /** Cursor change not yet on disk: one write per page instead of one per event. */
    private var cursorPersistPending = false
    private var metaPersistJob: Job? = null
    private val syncRequested = java.util.concurrent.atomic.AtomicBoolean(false)
    private var syncRunner: Job? = null
    private var historyLimit = HISTORY_PAGE_SIZE

    private val streaming = StringBuilder()

    /** Content fingerprints already shown, so a second copy of a message is dropped. */
    private val seenMessages = HashSet<String>()

    /** Text sent from this device and when, so its echoes are recognised whatever their label. */
    private val recentOutgoing = HashMap<String, Long>()

    /** Texts whose echo was already accepted; a second copy of the same echo is dropped. */
    private val echoAccepted = HashSet<String>()
    private val echoLock = Any()
    private var streamingItemId: String? = null

    private var socketJob: Job? = null
    private var draftSaveJob: Job? = null

    /** One list writer at a time: a full refresh and a pulse must not race the profile. */
    private val listMutex = Mutex()
    private var pulseJob: Job? = null
    private var listSyncJob: Job? = null
    private val pulseWake = Channel<Unit>(Channel.CONFLATED)
    private val pulseSyncCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val sessionEpoch = java.util.concurrent.atomic.AtomicInteger(0)
    private var consecutiveEmptyServerLists = 0

    private data class SessionIdentity(val epoch: Int, val profileId: String)

    /** Draft waiting for its debounce: (conversation id, text). */
    private var pendingDraft: Pair<String, String>? = null
    private var pollJob: Job? = null

    /** True while the WebSocket is delivering frames; polling must not relabel it. */
    @Volatile
    private var socketLive = false

    fun start() {
        if (profile != null) return
        val stored = tokens.load()
        if (stored == null) {
            _state.update { it.copy(phase = Phase.AUTH) }
            return
        }
        val saved = stored.migrate()
        if (saved != stored) tokens.save(saved)
        profile = saved
        val meta = saved.conversations.firstOrNull { it.id == saved.activeConversationId }
            ?: saved.conversations.firstOrNull()
        activeMeta = meta
        lastServerTs = meta?.lastEventTs ?: 0
        eventStore = meta?.let { EventStore(appContext, it.id) }
        _state.update {
            it.copy(
                phase = Phase.CHAT,
                signedInAs = saved.email ?: saved.userId,
                backgroundEnabled = saved.backgroundEnabled,
                conversations = saved.conversations,
                activeConversationId = meta?.id,
                conversationId = meta?.id,
                draft = meta?.draft.orEmpty(),
                screen = Screen.LIST,
            )
        }
        launchFrameConsumer()
        outbox = OutboxStore(appContext, profileKey(saved))
        registerNetworkMonitor()
        scope.launch {
            _state.update { it.copy(messages = eventStore?.load().orEmpty()) }
            restoreOutbox()
            refreshMemorySettings(saved)
            syncConversationList(saved, RefreshSource.AUTO)
            val latest = profile ?: saved
            val active = latest.conversations.firstOrNull { it.id == latest.activeConversationId }
                ?: latest.conversations.firstOrNull()
            if (active != null) activate(latest, active, open = false)
            flushOutbox()
        }
        startPulse()
    }

    fun login(rawToken: String) {
        val token = rawToken.trim()
        if (token.isEmpty() || _state.value.authBusy) return
        _state.update { it.copy(authBusy = true, authError = null) }
        scope.launch {
            when (val me = api.me(token)) {
                is ApiResult.Ok -> {
                    val userId = me.value.id
                    if (userId.isNullOrBlank()) {
                        _state.update { it.copy(authBusy = false, authError = "Token valid tetapi tanpa id pengguna.") }
                        return@launch
                    }
                    val previous = tokens.load()?.migrate()
                    val saved = if (previous != null && previous.userId == userId) {
                        previous.copy(token = token, email = me.value.email ?: previous.email)
                    } else {
                        TokenStore.Profile(
                            token = token,
                            userId = userId,
                            email = me.value.email,
                            profileId = UUID.randomUUID().toString(),
                            backgroundEnabled = previous?.backgroundEnabled ?: true,
                            cursorVersion = TokenStore.CURSOR_VERSION,
                        )
                    }
                    val meta = synchronized(this) {
                        sessionEpoch.incrementAndGet()
                        pulseJob?.cancel()
                        pulseJob = null
                        listSyncJob?.cancel()
                        listSyncJob = null
                        syncRunner?.cancel()
                        syncRunner = null
                        pulseCursor = 0
                        consecutiveEmptyServerLists = 0
                        tokens.save(saved)
                        profile = saved
                        conversation = null
                        lastSeq = 0
                        streaming.clear()
                        streamingItemId = null
                        outbox = OutboxStore(appContext, profileKey(saved))
                        activeMeta = saved.conversations.firstOrNull { it.id == saved.activeConversationId }
                            ?: saved.conversations.firstOrNull()
                        lastServerTs = activeMeta?.lastEventTs ?: 0
                        eventStore = activeMeta?.let { EventStore(appContext, it.id) }
                        activeMeta
                    }
                    registerNetworkMonitor()
                    _state.update {
                        it.copy(
                            phase = Phase.CHAT,
                            authBusy = false,
                            authError = null,
                            signedInAs = me.value.email ?: userId,
                            conversations = saved.conversations,
                            activeConversationId = meta?.id,
                            conversationId = meta?.id,
                            messages = emptyList(),
                            connection = Connection.OFFLINE,
                            screen = if (meta == null) Screen.LIST else Screen.CHAT,
                        )
                    }
                    launchFrameConsumer()
                    refreshMemorySettings(saved)
                    syncConversationList(saved, RefreshSource.AUTO)
                    val latest = profile ?: saved
                    val active = latest.conversations.firstOrNull { it.id == latest.activeConversationId }
                        ?: latest.conversations.firstOrNull()
                    if (active != null) {
                        activate(latest, active, open = false)
                    } else {
                        _state.update { it.copy(screen = Screen.LIST) }
                    }
                    restoreOutbox()
                    flushOutbox()
                    startPulse()
                }
                ApiResult.Unauthorized -> _state.update {
                    it.copy(authBusy = false, authError = "Token ditolak (401). Periksa kembali token Anda.")
                }
                is ApiResult.Http -> _state.update {
                    it.copy(authBusy = false, authError = "Gagal masuk (HTTP ${me.code}).")
                }
                else -> _state.update {
                    it.copy(authBusy = false, authError = "Tidak dapat menghubungi server. Periksa jaringan.")
                }
            }
        }
    }

    fun logout(expired: Boolean = false) {
        sessionEpoch.incrementAndGet()
        pulseJob?.cancel()
        pulseJob = null
        listSyncJob?.cancel()
        listSyncJob = null
        syncRunner?.cancel()
        syncRunner = null
        pulseCursor = 0
        consecutiveEmptyServerLists = 0
        socketJob?.cancel()
        pollJob?.cancel()
        draftSaveJob?.cancel()
        draftSaveJob = null
        pendingDraft = null
        outboxFlushJob?.cancel()
        outboxRetryJob?.cancel()
        outbox = null
        synchronized(echoLock) {
            recentOutgoing.clear()
            echoAccepted.clear()
        }
        seenMessages.clear()
        streamingItemId = null
        synchronized(streaming) { streaming.clear() }
        // Signing out must not leave the previous account's transcripts on the device.
        runCatching { java.io.File(appContext.filesDir, "chat").deleteRecursively() }
        runCatching { java.io.File(appContext.filesDir, "outbox").deleteRecursively() }
        synchronized(this) {
            tokens.clear()
            profile = null
            eventStore = null
            activeMeta = null
            conversation = null
            lastSeq = 0
            lastServerTs = 0
        }
        streaming.clear()
        _state.value = ChatUiState(
            phase = Phase.AUTH,
            authError = if (expired) "Sesi berakhir. Masukkan token lagi." else null,
        )
    }

    fun isSignedIn(): Boolean = profile != null

    fun activeTitle(): String = activeMeta?.title ?: "Agentic AI"

    fun showList() {
        screenRequest.incrementAndGet()
        flushPendingDraft()
        _state.update { it.copy(screen = Screen.LIST) }
        val current = profile ?: return
        startPulse()
        launchListSync(current, RefreshSource.AUTO)
    }

    /** The activity resumed; restart the pulse loop if the list is on screen. */
    fun onForeground() {
        if (_state.value.screen == Screen.LIST) startPulse()
    }

    /** Manual refresh from the list. Concurrent pulls share the in-flight request. */
    fun refreshConversations() {
        val current = profile ?: return
        if (_state.value.listRefreshing) return
        launchListSync(current, RefreshSource.MANUAL)
    }

    /**
     * Pulls every conversation the account already owns (fresh install, second device,
     * conversations started on the web) and merges it with what this device knows.
     * Local previews and sync cursors survive; server titles win over placeholders.
     */
    private data class ServerConversationList(
        val items: List<AppConversation>,
        /** True only when every page was read; an incomplete list must never prune local rows. */
        val complete: Boolean,
    )

    private suspend fun syncConversationList(
        current: TokenStore.Profile,
        source: RefreshSource = RefreshSource.AUTO,
        session: SessionIdentity? = currentSession(),
    ): Boolean = listMutex.withLock {
        if (session == null || !isCurrentSession(session)) return@withLock false
        _state.update { it.copy(listRefreshing = true, listRefreshSource = source) }
        try {
            val page = fetchServerConversations(current) ?: return@withLock false
            if (!isCurrentSession(session)) return@withLock false

            if (shouldIgnoreEmptyPage(page)) return@withLock false

            val merged = mergeFetchedList(page, session) ?: return@withLock true
            publishFetchedList(merged, page)
            fetchSummaries(current, page.items, session)
            true
        } finally {
            _state.update { it.copy(listRefreshing = false, listRefreshSource = null) }
        }
    }

    private data class MergedList(val all: List<ConversationMeta>, val previousActive: String?)

    /** Merge against the live profile, not the snapshot this call started with, so a draft saved
     * while the request was in flight is not dropped by a stale copy. */
    private fun mergeFetchedList(page: ServerConversationList, session: SessionIdentity): MergedList? {
        val previousActive = profile?.activeConversationId
        updateProfile(session) { latest ->
            val all = mergeServerConversations(
                local = latest.conversations,
                server = page.items,
                pruneMissing = page.complete,
            )
            latest.copy(
                conversations = all,
                activeConversationId = latest.activeConversationId
                    ?.takeIf { id -> all.any { it.id == id } } ?: all.firstOrNull()?.id,
            )
        }
        if (!isCurrentSession(session)) return null
        return MergedList(profile?.conversations ?: return null, previousActive)
    }

    private suspend fun publishFetchedList(merged: MergedList, page: ServerConversationList) {
        val all = merged.all
        // Read the live active id inside the update: a refresh started before the user switched
        // must not put the old conversation (and its title) back on screen.
        _state.update { state ->
            state.copy(
                conversations = all,
                activeConversationId = state.activeConversationId
                    ?.takeIf { id -> all.any { it.id == id } } ?: all.firstOrNull()?.id,
                lastSyncAt = clock(),
                listSyncError = null,
            )
        }
        merged.previousActive?.let { previous ->
            if (all.none { it.id == previous }) clearRemotelyDeletedActive(previous)
        }
        if (page.complete) {
            pulseCursor = maxOf(
                pulseCursor,
                page.items.maxOfOrNull { parseIso(it.updatedAt) ?: 0 } ?: 0,
            )
        }
    }

    /**
     * Incremental list refresh for Agent Pulse. One request updates every row's status;
     * only rows whose server `updated_at` moved ask for their newest messages.
     */
    private suspend fun syncConversationPulse(): Boolean {
        val current = profile
        val session = currentSession()
        if (current == null || session == null || !listMutex.tryLock()) return false
        try {
            val page = fetchPulseConversations(current) ?: return false
            if (!isCurrentSession(session)) return false
            applyPulsePage(current, page, session)
            return true
        } finally {
            listMutex.unlock()
        }
    }

    private suspend fun applyPulsePage(current: TokenStore.Profile, page: PulsePage, session: SessionIdentity) {
        if (!isCurrentSession(session)) return
        if (page.items.isEmpty()) {
            // An empty incremental page means "nothing changed", not "the account is empty".
            // Never let it erase an error raised by a suspicious full-list response.
            _state.update { it.copy(lastSyncAt = clock()) }
            pulseSyncCount.incrementAndGet()
            return
        }
        if (page.complete) {
            pulseCursor = maxOf(
                pulseCursor,
                page.items.maxOfOrNull { parseIso(it.updatedAt) ?: 0 } ?: 0,
            )
        }
        updateProfile(session) { latest ->
            latest.copy(
                conversations = mergeServerConversations(
                    local = latest.conversations,
                    server = page.items,
                    pruneMissing = false,
                ),
            )
        }
        if (!isCurrentSession(session)) return
        val all = profile?.conversations ?: return
        _state.update {
            it.copy(
                conversations = all,
                lastSyncAt = clock(),
            )
        }
        fetchSummaries(current, page.items, session)
        pulseSyncCount.incrementAndGet()
    }

    private data class PulsePage(val items: List<AppConversation>, val complete: Boolean)

    /** Every page of the incremental window, so a busy account cannot skip older updates. */
    private suspend fun fetchPulseConversations(current: TokenStore.Profile): PulsePage? {
        val items = ArrayList<AppConversation>()
        var pageId: String? = null
        var pages = 0
        do {
            when (
                val result = api.searchConversations(
                    token = current.token,
                    limit = 100,
                    pageId = pageId,
                    updatedAtGte = pulseCursor.takeIf { it > 0 },
                    sortOrder = "UPDATED_AT_DESC",
                )
            ) {
                is ApiResult.Ok -> {
                    items += result.value.items
                    pageId = result.value.nextPageId
                    pages++
                }
                ApiResult.Unauthorized -> {
                    expiredSession(current)
                    return null
                }
                else -> return null
            }
        } while (pageId != null && pages < MAX_CONVERSATION_PAGES)
        return PulsePage(items, complete = pageId == null)
    }

    private fun startPulse() {
        if (pulseJob?.isActive == true) {
            pulseWake.trySend(Unit)
            return
        }
        val epoch = sessionEpoch.get()
        pulseJob = scope.launch {
            while (isActive && sessionEpoch.get() == epoch) {
                var synced = true
                if (_state.value.screen == Screen.LIST && isAppForeground()) {
                    synced = runCatching { syncConversationPulse() }.getOrDefault(false)
                }
                if (!synced) {
                    delay(PULSE_RETRY_MS)
                    continue
                }
                withTimeoutOrNull(if (isAppForeground()) pulseIntervalMs else pulseBackgroundMs) {
                    pulseWake.receive()
                }
            }
        }
    }

    private fun summaryCandidates(
        local: List<ConversationMeta>,
        server: List<AppConversation>,
        now: Long,
    ): List<SummaryCandidate> {
        val candidates = LinkedHashMap<String, SummaryCandidate>()
        server.forEach { conv ->
            val meta = local.firstOrNull { it.id == conv.id } ?: return@forEach
            if (meta.nextSummaryAttemptAt > now) return@forEach
            val serverTs = parseIso(conv.updatedAt) ?: 0
            val neverFetched = meta.preview.isBlank() && meta.summaryFetchedAt == 0L
            val serverChanged = serverTs > 0 && serverTs > meta.summaryFetchedAt
            if (neverFetched || serverChanged) {
                candidates[conv.id] = SummaryCandidate(conv.id, serverTs, meta.summaryFailures)
            }
        }
        local.filter { it.preview.isBlank() && it.summaryFetchedAt == 0L && it.nextSummaryAttemptAt <= now }
            .forEach { meta ->
                candidates.putIfAbsent(meta.id, SummaryCandidate(meta.id, 0L, meta.summaryFailures))
            }
        return candidates.values
            .sortedWith(compareBy<SummaryCandidate> { it.failures }.thenByDescending { it.serverTs })
            .take(PULSE_FETCH_LIMIT)
    }

    private data class SummaryUpdate(
        val id: String,
        val text: String?,
        val timestampMs: Long,
        val serverTs: Long,
        val ok: Boolean,
    )

    private data class SummaryCandidate(
        val id: String,
        val serverTs: Long,
        val failures: Int,
    )

    /**
     * Fetches the newest agent reply for changed rows. The list endpoint has no
     * last-message field, so this is the only per-row request; it is capped and
     * concurrent so a large account cannot turn one pulse into a request storm.
     * Rows that never got a preview are queued too, so a fresh login fills the
     * whole list over a few pulses instead of only the newest page.
     */
    private suspend fun fetchSummaries(
        current: TokenStore.Profile,
        server: List<AppConversation>,
        session: SessionIdentity,
    ) {
        if (!isCurrentSession(session)) return
        val local = profile?.conversations ?: return
        val changed = summaryCandidates(local, server, clock())
        if (changed.isEmpty()) return
        val updates = coroutineScope {
            changed.map { candidate ->
                async(Dispatchers.IO) { summaryFor(current, candidate.id, candidate.serverTs) }
            }.awaitAll()
        }
        applySummaries(updates, session)
    }

    private suspend fun summaryFor(
        current: TokenStore.Profile,
        conversationId: String,
        serverTs: Long,
    ): SummaryUpdate = when (val result = api.lastMessages(current.token, conversationId, PULSE_MESSAGE_LIMIT)) {
        is ApiResult.Ok -> {
            val messages = result.value.items.mapNotNull {
                EventMapper.map(it) as? EventMapper.Mapped.Message
            }
            val reply = messages.firstOrNull { !it.mine && it.text.isNotBlank() }
            SummaryUpdate(
                id = conversationId,
                text = reply?.text,
                timestampMs = reply?.timestampMs ?: 0,
                serverTs = serverTs,
                ok = true,
            )
        }
        else -> SummaryUpdate(conversationId, null, 0, serverTs, ok = false)
    }

    private fun applySummaries(updates: List<SummaryUpdate>, session: SessionIdentity) {
        if (updates.isEmpty() || !isCurrentSession(session)) return
        val byId = updates.associateBy { it.id }
        val activeId = _state.value.activeConversationId
        val viewingChat = _state.value.screen == Screen.CHAT
        val now = clock()
        updateProfile(session) { current ->
            current.copy(
                conversations = sortConversations(
                    current.conversations.map { meta ->
                        byId[meta.id]?.let { update -> applySummary(meta, update, viewingChat, activeId, now) } ?: meta
                    },
                ),
            )
        }
        if (!isCurrentSession(session)) return
        val all = profile?.conversations ?: return
        _state.update { it.copy(conversations = all) }
    }

    private fun applySummary(
        meta: ConversationMeta,
        update: SummaryUpdate,
        viewingChat: Boolean,
        activeId: String?,
        now: Long,
    ): ConversationMeta {
        val hasAgent = update.ok && update.text != null && update.timestampMs > 0
        val text = update.text
            ?.takeIf { hasAgent }
            ?.replace('\n', ' ')
            ?.trim()
            ?.take(PULSE_PREVIEW_MAX)
            ?.takeIf { it.isNotBlank() }
        val replyAt = if (hasAgent) maxOf(meta.lastReplyAt, update.timestampMs) else meta.lastReplyAt
        val seenAt = if (hasAgent && viewingChat && meta.id == activeId) {
            maxOf(meta.lastSeenAgentReplyAt, update.timestampMs)
        } else {
            meta.lastSeenAgentReplyAt
        }
        val failures = if (update.ok) 0 else meta.summaryFailures + 1
        return meta.copy(
            preview = text ?: meta.preview,
            lastReplyAt = replyAt,
            lastSeenAgentReplyAt = seenAt,
            updatedAt = if (hasAgent) maxOf(meta.updatedAt, update.timestampMs) else meta.updatedAt,
            summaryFetchedAt = if (update.ok && update.serverTs > 0) {
                maxOf(meta.summaryFetchedAt, update.serverTs)
            } else {
                meta.summaryFetchedAt
            },
            summaryFailures = failures,
            nextSummaryAttemptAt = nextSummaryAttempt(update, failures, now),
            unread = unreadAfterSummary(meta, update, hasAgent, viewingChat, activeId),
        )
    }

    private fun unreadAfterSummary(
        meta: ConversationMeta,
        update: SummaryUpdate,
        hasAgent: Boolean,
        viewingChat: Boolean,
        activeId: String?,
    ): Boolean = when {
        !hasAgent -> meta.unread
        viewingChat && meta.id == activeId -> false
        meta.lastSeenAgentReplyAt <= 0 -> meta.lastReadAt > 0 || meta.summaryFetchedAt > 0
        update.timestampMs > meta.lastSeenAgentReplyAt -> true
        else -> meta.unread
    }

    private fun nextSummaryAttempt(update: SummaryUpdate, failures: Int, now: Long): Long = when {
        !update.ok -> now + summaryRetryDelayMs(failures)
        update.serverTs > 0 -> 0
        else -> now + SUMMARY_LOCAL_RETRY_MS
    }

    private fun summaryRetryDelayMs(failures: Int): Long {
        val factor = 1L shl (failures - 1).coerceIn(0, SUMMARY_RETRY_MAX_SHIFT)
        return minOf(SUMMARY_RETRY_BASE_MS * factor, SUMMARY_RETRY_MAX_MS)
    }

    private fun markConversationRead(id: String) {
        val meta = profile?.conversations?.firstOrNull { it.id == id } ?: return
        val seenAt = maxOf(meta.lastSeenAgentReplyAt, meta.lastReplyAt)
        if (!meta.unread && meta.lastReadAt > 0 && meta.lastSeenAgentReplyAt == seenAt) return
        updateProfile { current ->
            current.copy(
                conversations = current.conversations.map {
                    if (it.id == id) {
                        it.copy(lastReadAt = clock(), lastSeenAgentReplyAt = seenAt, unread = false)
                    } else {
                        it
                    }
                },
            )
        }
        val all = profile?.conversations ?: return
        if (activeMeta?.id == id) activeMeta = all.firstOrNull { it.id == id } ?: activeMeta
        _state.update { it.copy(conversations = all) }
    }

    /** Keeps the active row's ring in sync with the chat header without a list request. */
    private fun updateActiveMetaStatus(execution: String?, sandbox: String? = null) {
        val meta = activeMeta ?: return
        val updated = meta.copy(
            executionStatus = execution ?: meta.executionStatus,
            sandboxStatus = sandbox ?: meta.sandboxStatus,
        )
        if (updated == meta) return
        activeMeta = updated
        updateProfile { current ->
            current.copy(
                conversations = current.conversations.map {
                    if (it.id == updated.id) {
                        it.copy(
                            executionStatus = updated.executionStatus,
                            sandboxStatus = updated.sandboxStatus,
                        )
                    } else {
                        it
                    }
                },
            )
        }
        val all = profile?.conversations ?: return
        activeMeta = all.firstOrNull { it.id == updated.id } ?: updated
        _state.update { it.copy(conversations = all) }
    }

    private fun shouldIgnoreEmptyPage(page: ServerConversationList): Boolean {
        if (!page.complete || page.items.isNotEmpty()) {
            consecutiveEmptyServerLists = 0
            return false
        }
        val localServerSeen = profile?.conversations?.count { it.serverSeen } ?: 0
        if (localServerSeen == 0) {
            consecutiveEmptyServerLists = 0
            return false
        }
        consecutiveEmptyServerLists++
        if (consecutiveEmptyServerLists >= 2) return false
        _state.update { it.copy(listSyncError = appContext.getString(R.string.list_empty_server_guard)) }
        return true
    }

    private suspend fun fetchServerConversations(current: TokenStore.Profile): ServerConversationList? {
        val items = ArrayList<AppConversation>()
        var pageId: String? = null
        var pages = 0
        do {
            when (val result = api.searchConversations(current.token, limit = 100, pageId = pageId)) {
                is ApiResult.Ok -> {
                    items += result.value.items
                    pageId = result.value.nextPageId
                    pages++
                }
                ApiResult.Unauthorized -> {
                    expiredSession(current)
                    return null
                }
                else -> {
                    _state.update {
                        it.copy(listSyncError = appContext.getString(R.string.list_sync_failed))
                    }
                    return null
                }
            }
        } while (pageId != null && pages < MAX_CONVERSATION_PAGES)
        return ServerConversationList(items, complete = pageId == null)
    }

    /** A conversation deleted on the web must also leave the device, including its transcript. */
    private suspend fun clearRemotelyDeletedActive(id: String) {
        socketJob?.cancel()
        pollJob?.cancel()
        runCatching { EventStore(appContext, id).clear() }
        activeMeta = null
        conversation = null
        eventStore = null
        lastServerTs = 0
        _state.update {
            it.copy(
                messages = emptyList(),
                screen = Screen.LIST,
                conversationId = null,
                draft = "",
                streamingText = "",
                streamingActive = false,
                loadingHistory = false,
                executionStatus = null,
                sandboxStatus = null,
                contextWindow = 0,
                perTurnToken = 0,
                agentActionBusy = false,
                conversationGone = false,
                banner = appContext.getString(R.string.list_active_removed),
            )
        }
    }

    /** Server titles win over placeholders; local preview, cursor, rename and draft survive. */
    internal fun mergeServerConversations(
        local: List<ConversationMeta>,
        server: List<AppConversation>,
        pruneMissing: Boolean = false,
    ): List<ConversationMeta> {
        val localById = local.associateBy { it.id }
        val merged = server.distinctBy { it.id }.map { conv -> mergeServerRow(conv, localById[conv.id]) }
        val known = merged.map { it.id }.toSet()
        // A complete server list is authoritative for rows it has shown before. A brand-new
        // local row has never been seen and may simply not be indexed yet.
        val onlyLocal = local.filter { meta ->
            meta.id !in known && (!pruneMissing || !meta.serverSeen)
        }
        return sortConversations(merged + onlyLocal)
    }

    private fun mergeServerRow(conv: AppConversation, known: ConversationMeta?): ConversationMeta {
        val base = known ?: ConversationMeta(id = conv.id)
        val primary = conv.repositories.firstOrNull { it.primary } ?: conv.repositories.firstOrNull()
        val repo = conv.selectedRepository?.trim()?.takeIf { it.isNotBlank() }
            ?: primary?.repository?.trim()?.takeIf { it.isNotBlank() }
        return base.copy(
            title = serverTitle(conv, known),
            updatedAt = maxOf(parseIso(conv.updatedAt) ?: 0L, base.updatedAt),
            executionStatus = conv.executionStatus ?: base.executionStatus,
            sandboxStatus = conv.sandboxStatus ?: base.sandboxStatus,
            repoProvider = (conv.gitProvider ?: primary?.gitProvider)
                ?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
            repoFullName = repo,
            repoBranch = (conv.selectedBranch ?: primary?.branch)
                ?.trim()?.takeIf { it.isNotBlank() },
            repoStatus = primary?.status?.trim()?.takeIf { it.isNotBlank() },
            serverSeen = true,
        )
    }

    private fun serverTitle(conv: AppConversation, known: ConversationMeta?): String = known?.customTitle
        ?: conv.title?.takeIf { it.isNotBlank() }
        ?: known?.title
        ?: DEFAULT_TITLE

    /** Pinned rows first, then recency. Every list mutation goes through this order. */
    private fun sortConversations(items: List<ConversationMeta>): List<ConversationMeta> =
        items.sortedWith(compareByDescending<ConversationMeta> { it.pinned }.thenByDescending { it.updatedAt })

    private fun parseIso(value: String?): Long? = runCatching {
        value?.let { java.time.Instant.parse(it).toEpochMilli() }
    }.getOrNull()

    /** Optimistically renames locally, then persists the title so the web UI sees it too. */
    fun renameConversation(id: String, title: String) {
        val clean = title.trim().replace('\n', ' ').take(60)
        if (clean.isEmpty()) return
        updateProfile { current ->
            current.copy(
                conversations = current.conversations.map {
                    if (it.id == id) it.copy(title = clean, customTitle = clean) else it
                },
            )
        }
        if (activeMeta?.id == id) activeMeta = activeMeta?.copy(title = clean, customTitle = clean)
        _state.update { state ->
            state.copy(
                conversations = state.conversations.map {
                    if (it.id == id) it.copy(title = clean, customTitle = clean) else it
                },
                listSyncError = null,
            )
        }
        val current = profile ?: return
        scope.launch { syncConversationTitle(current, id, clean) }
    }

    private suspend fun syncConversationTitle(current: TokenStore.Profile, id: String, title: String) {
        when (val result = api.updateConversationTitle(current.token, id, title)) {
            is ApiResult.Ok -> {
                val serverTitle = result.value.title?.takeIf { it.isNotBlank() } ?: title
                applyConversationTitle(id, serverTitle)
            }
            is ApiResult.Unauthorized -> logout(expired = true)
            is ApiResult.Http -> {
                _state.update { it.copy(listSyncError = appContext.getString(R.string.title_sync_failed)) }
            }
            is ApiResult.Network, is ApiResult.Decode -> {
                _state.update { it.copy(listSyncError = appContext.getString(R.string.title_sync_failed)) }
            }
        }
    }

    private fun applyConversationTitle(id: String, title: String) {
        updateProfile { current ->
            current.copy(
                conversations = current.conversations.map {
                    if (it.id == id) it.copy(title = title, customTitle = title) else it
                },
            )
        }
        if (activeMeta?.id == id) activeMeta = activeMeta?.copy(title = title, customTitle = title)
        _state.update { state ->
            state.copy(
                conversations = state.conversations.map {
                    if (it.id == id) it.copy(title = title, customTitle = title) else it
                },
                listSyncError = null,
            )
        }
    }

    /** Pins or unpins a row locally; pinning is a device preference, not server state. */
    fun setPinned(id: String, pinned: Boolean) {
        updateConversationFlag(id) { it.copy(pinned = pinned) }
    }

    /** Archives or restores a row locally; archived rows stay searchable and deletable. */
    fun setArchived(id: String, archived: Boolean) {
        updateConversationFlag(id) { it.copy(archived = archived) }
    }

    private fun updateConversationFlag(id: String, transform: (ConversationMeta) -> ConversationMeta) {
        updateProfile { current ->
            current.copy(
                conversations = sortConversations(
                    current.conversations.map {
                        if (it.id == id) transform(it) else it
                    },
                ),
            )
        }
        if (activeMeta?.id == id) activeMeta = activeMeta?.let(transform)
        _state.update { state ->
            state.copy(
                conversations = sortConversations(
                    state.conversations.map {
                        if (it.id == id) transform(it) else it
                    },
                ),
            )
        }
    }

    fun openConversation(id: String) {
        val current = profile ?: return
        val meta = current.conversations.firstOrNull { it.id == id } ?: return
        pulseJob?.cancel()
        markConversationRead(id)
        val request = screenRequest.incrementAndGet()
        if (activeMeta?.id == id && conversation != null) {
            _state.update { it.copy(screen = Screen.CHAT) }
            return
        }
        val previousMeta = activeMeta
        if (previousMeta?.id != id) {
            // Switch right away: the old transcript must never be shown under the new title,
            // and moving activeMeta now fences every in-flight sync of the old conversation.
            activeMeta = meta
            updateProfile { it.copy(activeConversationId = id) }
            _state.update {
                it.copy(
                    screen = Screen.CHAT,
                    activeConversationId = id,
                    conversationId = id,
                    messages = emptyList(),
                    streamingText = "",
                    streamingActive = false,
                    loadingHistory = true,
                    banner = null,
                    error = null,
                    executionStatus = null,
                    sandboxStatus = null,
                )
            }
        }
        scope.launch {
            runCatching { activate(current, meta, screenRequest = request) }
                .onFailure {
                    if (activeMeta?.id == id) activeMeta = previousMeta
                    previousMeta?.let { meta -> updateProfile { it.copy(activeConversationId = meta.id) } }
                    _state.update { s ->
                        s.copy(
                            loadingHistory = false,
                            activeConversationId = previousMeta?.id,
                            conversationId = previousMeta?.id,
                            banner = "Gagal membuka percakapan: ${it.message}",
                        )
                    }
                }
        }
    }

    /**
     * Starts one more conversation on the account's sandbox. The server counts every
     * conversation against the daily quota, so this only ever happens on user request.
     */
    fun newConversation() {
        val current = profile ?: return
        if (_state.value.creating) return
        pulseJob?.cancel()
        // Setup can take minutes. Remember which conversation the user was looking at so the
        // finished conversation only opens the screen if they did not move on in the meantime.
        val generation = activationGeneration.get()
        _state.update { it.copy(creating = true, banner = "Membuat percakapan baru…") }
        scope.launch {
            try {
                // A null conversation id asks the server to mint a fresh conversation.
                // Reusing the active sandbox avoids provisioning a second one and makes the
                // new chat start much faster; the server still owns the quota decision.
                val started = api.startConversation(
                    current.token,
                    StartConversationRequest(sandboxId = conversation?.sandboxId),
                )
                when (started) {
                    is ApiResult.Ok -> {
                        val task = awaitStartTask(current, started.value.id)
                        if (task == null) {
                            _state.update { it.copy(banner = "Gagal menyiapkan percakapan. Coba lagi nanti.") }
                            return@launch
                        }
                        adoptStartedConversation(current, task, generation)
                    }
                    ApiResult.Unauthorized -> expiredSession(current)
                    is ApiResult.Http -> _state.update {
                        it.copy(banner = "Server menolak membuat percakapan (HTTP ${started.code}).")
                    }
                    else -> _state.update {
                        it.copy(banner = "Tidak ada koneksi saat membuat percakapan.")
                    }
                }
            } catch (t: Throwable) {
                _state.update { it.copy(banner = "Gagal membuat percakapan: ${t.message ?: t::class.simpleName}") }
            } finally {
                _state.update { it.copy(creating = false) }
            }
        }
    }

    /**
     * Adds the conversation the server just finished preparing. It only opens the screen when
     * the user is still where they were when they asked: setup can take minutes, and a finished
     * conversation must never yank the screen away from the one they moved to.
     */
    private suspend fun adoptStartedConversation(current: TokenStore.Profile, task: StartTask, generation: Int) {
        val id = task.appConversationId
        if (id.isNullOrBlank()) {
            _state.update { it.copy(banner = "Server tidak mengembalikan id percakapan.") }
            return
        }
        val meta = ConversationMeta(id = id, title = "Percakapan baru", updatedAt = clock())
        val stillHere = activationGeneration.get() == generation
        updateProfile { latest ->
            latest.copy(
                conversations = listOf(meta) + latest.conversations.filterNot { it.id == id },
                activeConversationId = if (stillHere) id else latest.activeConversationId,
            )
        }
        _state.update {
            it.copy(
                conversations = listOf(meta) + it.conversations.filterNot { c -> c.id == id },
                banner = if (stillHere) null else "Percakapan baru siap. Buka dari daftar.",
            )
        }
        if (stillHere) activate(profile ?: current, meta)
    }

    fun deleteConversation(id: String) = deleteConversations(setOf(id))

    /**
     * Deletes every requested conversation. Successful deletes leave the device; failed
     * ones stay so a later refresh cannot resurrect a row the server still owns.
     */
    fun deleteConversations(ids: Set<String>) {
        if (ids.isEmpty()) return
        val current = profile ?: return
        scope.launch {
            val deleted = LinkedHashSet<String>()
            var failed = 0
            var unauthorized = false
            // The active conversation is the one the server is most likely to still be
            // tearing down, so remove it last and leave the other rows deletable.
            val ordered = ids.sortedBy { it == current.activeConversationId }
            for (id in ordered) {
                when (val result = runCatching { api.deleteConversation(current.token, id) }.getOrNull()) {
                    is ApiResult.Ok -> deleted += id
                    is ApiResult.Unauthorized -> {
                        unauthorized = true
                        break
                    }
                    else -> failed++
                }
            }
            if (unauthorized) {
                expiredSession(current)
                return@launch
            }
            if (deleted.isEmpty()) {
                _state.update { it.copy(banner = deleteFailureMessage(failed)) }
                return@launch
            }
            deleted.forEach { runCatching { EventStore(appContext, it).clear() } }
            val latest = profile ?: current
            val remaining = latest.conversations.filterNot { it.id in deleted }
            val wasActive = latest.activeConversationId in deleted
            val nextId = if (wasActive) remaining.firstOrNull()?.id else latest.activeConversationId
            updateProfile { it.copy(conversations = remaining, activeConversationId = nextId) }
            _state.update { it.copy(conversations = remaining, activeConversationId = nextId) }
            if (wasActive) {
                val meta = remaining.firstOrNull { it.id == nextId }
                if (meta == null) {
                    socketJob?.cancel()
                    pollJob?.cancel()
                    activeMeta = null
                    conversation = null
                    eventStore = null
                    lastServerTs = 0
                    _state.update {
                        it.copy(
                            messages = emptyList(),
                            screen = Screen.LIST,
                            conversationId = null,
                            draft = "",
                            streamingText = "",
                            streamingActive = false,
                            loadingHistory = false,
                            executionStatus = null,
                            sandboxStatus = null,
                            contextWindow = 0,
                            perTurnToken = 0,
                            agentActionBusy = false,
                            conversationGone = false,
                        )
                    }
                } else {
                    activate(profile ?: latest, meta)
                }
            }
            if (failed > 0) {
                _state.update { it.copy(banner = deleteFailureMessage(failed)) }
            }
        }
    }

    private fun deleteFailureMessage(failed: Int): String = if (failed == 1) {
        appContext.getString(R.string.list_delete_failed)
    } else {
        appContext.getString(R.string.list_delete_many_failed, failed)
    }

    fun send(text: String, attachments: List<OutgoingAttachment> = emptyList()) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        // Claimed synchronously: a second tap used to queue the same message again and deliver
        // it twice. Reading the state flag was not enough, because it is set inside the coroutine.
        if (!sendGate.compareAndSet(false, true)) return
        // Clear before the network call: the optimistic bubble already carries the text, and
        // leaving it in the composer made a slow or failed send look like it was never sent.
        clearDraft()
        scope.launch {
            try {
                sendMutex.withLock {
                    val current = profile ?: return@withLock
                    val conversationId = conversation?.id ?: activeMeta?.id ?: return@withLock
                    val clientId = UUID.randomUUID().toString()
                    val local = ChatMessage(
                        id = "local-$clientId",
                        text = trimmed.ifBlank { appContext.getString(R.string.attachment_only) },
                        mine = true,
                        timestampMs = clock(),
                        state = SendState.PENDING,
                        clientId = clientId,
                    )
                    rememberOutgoing(trimmed)
                    outgoingText[local.id] = trimmed
                    if (attachments.isNotEmpty()) outgoingAttachments[local.id] = attachments
                    eventStore?.upsert(local)
                    publish(local)
                    // Persisted before the request, so a process death cannot lose the tap.
                    persistOutbox(
                        message = local,
                        conversationId = conversationId,
                        text = trimmed,
                        hadAttachments = attachments.isNotEmpty(),
                        resetAttempts = true,
                    )
                    _state.update { it.copy(sending = true) }
                    try {
                        deliver(current, local, attachments, trimmed)
                    } finally {
                        _state.update { it.copy(sending = false) }
                    }
                }
            } finally {
                sendGate.set(false)
            }
        }
    }

    fun resend(messageId: String) {
        val message = _state.value.messages.firstOrNull { it.id == messageId } ?: return
        if (message.state != SendState.FAILED && message.state != SendState.PENDING) return
        if (!sendGate.compareAndSet(false, true)) return
        scope.launch {
            try {
                sendMutex.withLock {
                    val current = profile ?: return@withLock
                    val conversationId = conversation?.id ?: activeMeta?.id ?: return@withLock
                    val clientId = message.clientId ?: UUID.randomUUID().toString()
                    val retried = message.copy(state = SendState.PENDING, failure = "", clientId = clientId)
                    updateMessage(retried)
                    persistOutbox(
                        message = retried,
                        conversationId = conversationId,
                        text = outgoingText[message.id] ?: message.text,
                        hadAttachments = outgoingAttachments.containsKey(message.id),
                        resetAttempts = true,
                    )
                    _state.update { it.copy(sending = true) }
                    try {
                        deliver(
                            current,
                            retried,
                            outgoingAttachments[message.id].orEmpty(),
                            outgoingText[message.id] ?: message.text,
                        )
                    } finally {
                        _state.update { it.copy(sending = false) }
                    }
                }
            } finally {
                sendGate.set(false)
            }
        }
    }

    /**
     * Rewrites a failed message and queues it again. Only FAILED messages are editable: a
     * delivered message is server history and a pending one is still owned by the sender.
     */
    fun editFailedMessage(messageId: String, newText: String): Boolean {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return false
        val message = _state.value.messages.firstOrNull { it.id == messageId } ?: return false
        if (message.state != SendState.FAILED) return false
        val clientId = UUID.randomUUID().toString()
        val edited = message.copy(text = trimmed, state = SendState.PENDING, failure = "", clientId = clientId)
        scope.launch {
            updateMessage(edited)
            outgoingText[edited.id] = trimmed
            val conversationId = conversation?.id ?: activeMeta?.id
            message.clientId?.let { outbox?.remove(it) }
            if (conversationId != null) {
                persistOutbox(
                    message = edited,
                    conversationId = conversationId,
                    text = trimmed,
                    hadAttachments = outgoingAttachments.containsKey(message.id),
                    resetAttempts = true,
                )
            }
            flushOutbox()
        }
        return true
    }

    /** Removes a failed or not-yet-sent message locally; a delivered one cannot be deleted. */
    fun deleteMessage(messageId: String): Boolean {
        val message = _state.value.messages.firstOrNull { it.id == messageId } ?: return false
        if (message.state == SendState.SENT) return false
        scope.launch {
            eventStore?.remove(messageId)
            outgoingText.remove(messageId)
            outgoingAttachments.remove(messageId)
            message.clientId?.let { outbox?.remove(it) }
            val pending = outbox?.count() ?: 0
            _state.update { state ->
                state.copy(
                    messages = state.messages.filterNot { it.id == messageId },
                    outboxPending = pending,
                )
            }
        }
        return true
    }

    /** Stops the attachment upload of the message being sent; the send then fails cleanly. */
    fun cancelUpload() {
        uploadCancelled.set(true)
        _state.update { state -> state.copy(upload = state.upload?.copy(cancelling = true)) }
    }

    /** Interrupt the agent's current run; the sandbox and its session stay alive. */
    fun pauseAgent() {
        val current = profile ?: return
        if (_state.value.agentActionBusy) return
        _state.update { it.copy(agentActionBusy = true) }
        scope.launch {
            try {
                val conv = conversation ?: fetchConversation(current)
                if (conv == null) {
                    _state.update { it.copy(banner = "Percakapan tidak ditemukan di server.") }
                    return@launch
                }
                conversation = conv
                val url = conv.conversationUrl
                val key = conv.sessionApiKey
                if (url.isNullOrBlank() || key.isNullOrBlank()) {
                    _state.update { it.copy(banner = "Sesi agen belum siap untuk dijeda.") }
                    return@launch
                }
                when (val result = api.interruptConversation(url, key)) {
                    is ApiResult.Ok -> _state.update {
                        it.copy(executionStatus = "paused", streamingActive = false, streamingText = "")
                    }
                    ApiResult.Unauthorized -> expiredSession(current)
                    is ApiResult.Http -> if (result.code == 409) {
                        _state.update { it.copy(executionStatus = "paused") }
                    } else {
                        _state.update { it.copy(banner = "Gagal menjeda agen (HTTP ${result.code}).") }
                    }
                    else -> _state.update { it.copy(banner = "Tidak ada koneksi saat menjeda agen.") }
                }
            } finally {
                _state.update { it.copy(agentActionBusy = false) }
            }
        }
    }

    /** Resume the agent run after an interrupt, waking a paused sandbox first if needed. */
    fun resumeAgent() {
        val current = profile ?: return
        if (_state.value.agentActionBusy) return
        _state.update { it.copy(agentActionBusy = true) }
        scope.launch {
            try {
                var conv = conversation ?: fetchConversation(current)
                if (conv == null) {
                    _state.update { it.copy(banner = "Percakapan tidak ditemukan di server.") }
                    return@launch
                }
                conv = wakeSandboxIfNeeded(current, conv)
                conversation = conv
                val url = conv.conversationUrl
                val key = conv.sessionApiKey
                if (url.isNullOrBlank() || key.isNullOrBlank()) {
                    _state.update { it.copy(banner = "Sesi agen belum siap untuk dijalankan.") }
                    return@launch
                }
                when (val result = api.runConversation(url, key)) {
                    is ApiResult.Ok -> _state.update { it.copy(executionStatus = "running") }
                    ApiResult.Unauthorized -> expiredSession(current)
                    is ApiResult.Http -> if (result.code == 409) {
                        _state.update { it.copy(executionStatus = "running") }
                    } else {
                        _state.update { it.copy(banner = "Gagal menjalankan agen (HTTP ${result.code}).") }
                    }
                    else -> _state.update { it.copy(banner = "Tidak ada koneksi saat menjalankan agen.") }
                }
            } finally {
                _state.update { it.copy(agentActionBusy = false) }
            }
        }
    }

    /**
     * Shared memory lives on the platform: the agent writes MEMORY.md in its sandbox and a
     * server callback stores it on the user record, which is injected into new conversations.
     * The app only flips the switch and shows the text; only the agent may rewrite it.
     */
    fun setMemoryEnabled(enabled: Boolean) {
        val current = profile ?: return
        // The switch flips immediately; writes are serialised so two quick taps can never
        // reach the server out of order and leave it on the older value.
        memoryTarget = enabled
        _state.update { it.copy(memoryEnabled = enabled, memoryBusy = true) }
        scope.launch {
            memoryLock.withLock {
                while (true) {
                    val target = memoryTarget ?: break
                    memoryTarget = null
                    when (val result = api.setMemoryEnabled(current.token, target)) {
                        is ApiResult.Ok -> Unit
                        ApiResult.Unauthorized -> {
                            expiredSession(current)
                            return@withLock
                        }
                        else -> if (memoryTarget == null) {
                            _state.update {
                                it.copy(
                                    memoryEnabled = !target,
                                    banner = "Gagal menyimpan pengaturan memori. Coba lagi.",
                                )
                            }
                        }
                    }
                }
                _state.update { it.copy(memoryBusy = false) }
            }
        }
    }

    private suspend fun refreshMemorySettings(current: TokenStore.Profile) {
        when (val result = api.settings(current.token)) {
            is ApiResult.Ok -> _state.update {
                it.copy(
                    memoryEnabled = result.value.enableMemoryContext,
                    memoryContext = result.value.memoryContext.orEmpty(),
                )
            }
            ApiResult.Unauthorized -> expiredSession(current)
            else -> Unit
        }
    }

    fun setBackgroundEnabled(enabled: Boolean) {
        updateProfile { it.copy(backgroundEnabled = enabled) }
        _state.update { it.copy(backgroundEnabled = enabled) }
    }

    /** Shows one more block of older messages from the local store. */
    fun loadOlderMessages() {
        val store = eventStore ?: return
        historyLimit += HISTORY_PAGE_SIZE
        scope.launch {
            val loaded = runCatching { store.load(historyLimit) }.getOrNull() ?: return@launch
            val storedCount = runCatching { store.count() }.getOrDefault(loaded.size)
            // Merge, never replace: a bubble that is still only in memory (sending, failed,
            // or just streamed) is not on disk yet and would vanish from the screen.
            _state.update { state ->
                val existing = state.messages.mapTo(HashSet(state.messages.size)) { it.id }
                val added = loaded.count { it.id !in existing }
                val byId = LinkedHashMap<String, ChatMessage>(loaded.size + state.messages.size)
                loaded.forEach { byId[it.id] = it }
                state.messages.forEach { byId.putIfAbsent(it.id, it) }
                state.copy(
                    messages = byId.values.sortedBy { it.timestampMs },
                    // A load that adds nothing means the store has nothing older to show.
                    // Keeping the offer alive would trap the auto-loader on an empty block.
                    moreHistoryAvailable = storedCount > loaded.size && added > 0,
                )
            }
        }
    }

    /** The OS refused the background stream; polling through WorkManager still runs. */
    fun noteBackgroundUnavailable() {
        _state.update {
            it.copy(banner = "Koneksi latar dibatasi sistem. Notifikasi tetap dipertahankan agar balasan masuk.")
        }
    }

    /** Without POST_NOTIFICATIONS the reply is stored but the shade stays empty. */
    fun noteNotificationsBlocked() {
        _state.update {
            it.copy(banner = "Notifikasi diblokir. Aktifkan di Setelan > Aplikasi > Agentic AI > Notifikasi.")
        }
    }

    fun clearBanner() {
        _state.update { it.copy(banner = null, error = null) }
    }

    /** Offered after the server reports the active conversation is gone (410). */
    fun startFreshConversation() = newConversation()

    suspend fun syncNow() {
        val current = profile ?: return
        val conv = conversation ?: ensureConversation(current)
        if (conv != null) syncEvents(current, conv, notify = !isAppForeground())
        flushOutboxNow()
    }

    private fun launchFrameConsumer() {
        if (consumerStarted.trySend(Unit).isSuccess) {
            scope.launch {
                while (isActive) {
                    handleInbound(inbound.receive())
                    // A reconnected socket can replay a whole backlog back-to-back. Drain
                    // everything already queued and persist the cursor once for the burst
                    // instead of sealing the profile once per durable frame.
                    while (true) {
                        val next = inbound.tryReceive().getOrNull() ?: break
                        handleInbound(next)
                    }
                    flushCursor()
                }
            }
        }
    }

    private suspend fun handleInbound(item: Inbound) {
        // A frame queued before the user switched belongs to the old conversation.
        if (!isCurrent(item.conversationId)) return
        runCatching { processFrame(item.frame) }
    }

    /**
     * The OkHttp callback must never block. When the bounded buffer is full the frame is
     * dropped and a REST catch-up is requested, so a burst cannot grow memory without bound
     * and no durable message is lost for good.
     */
    internal fun enqueueInbound(item: Inbound): Boolean {
        val accepted = inbound.trySend(item).isSuccess
        if (!accepted) {
            inboundDropped.incrementAndGet()
            requestSync()
        }
        return accepted
    }

    /**
     * Switching conversations is serialised: two overlapping activations used to fight
     * over the shared active conversation and show the wrong history.
     */
    private suspend fun activate(
        current: TokenStore.Profile,
        meta: ConversationMeta,
        open: Boolean = true,
        screenRequest: Int? = null,
    ) {
        val generation = activationGeneration.incrementAndGet()
        val updated = activateMutex.withLock {
            if (generation != activationGeneration.get()) return
            activateState(current, meta, open, screenRequest)
        }
        // Everything below hits the network, so it runs outside the lock: opening the next
        // conversation must not wait for this one's download to finish.
        if (generation != activationGeneration.get()) return
        when (val ensured = ensureConversationStatus(updated)) {
            is EnsureResult.Ready -> {
                val conv = ensured.conversation
                if (!isCurrent(conv.id)) return
                syncEvents(updated, conv, notify = false)
                if (!isCurrent(conv.id)) return
            }
            EnsureResult.Gone -> {
                _state.update { it.copy(loadingHistory = false) }
                return
            }
            EnsureResult.Offline -> {
                // Offline is not "missing": keep the cached transcript, start the stream and
                // let its backoff reconnect as soon as the network returns.
                _state.update { it.copy(loadingHistory = false, connection = Connection.OFFLINE) }
            }
        }
        _state.update { it.copy(loadingHistory = false) }
        startStream()
        startPolling()
        flushOutbox()
    }

    private fun isLatestScreenRequest(request: Int?): Boolean = request == null || request == screenRequest.get()

    /** Local part of a switch: cancels the old streams, resets cursors, shows the cache. */
    private suspend fun activateState(
        current: TokenStore.Profile,
        meta: ConversationMeta,
        open: Boolean,
        screenRequest: Int?,
    ): TokenStore.Profile {
        flushPendingDraft()
        // A burst may have left the old conversation's cursor pending; write it before the
        // active meta changes so it lands on the right row.
        flushCursor()
        val session = currentSession()
        if (session == null || !isCurrentSession(session)) return current
        // Write through the live profile, never the caller's pre-read snapshot: markConversationRead
        // and pulse summaries may have changed the same row while activation was waiting.
        updateProfile(session) { it.copy(activeConversationId = meta.id) }
        val updated = profile ?: current
        val freshMeta = updated.conversations.firstOrNull { it.id == meta.id } ?: meta
        socketJob?.cancel()
        pollJob?.cancel()
        conversation = null
        lastSeq = 0
        lastServerTs = freshMeta.lastEventTs
        streaming.clear()
        streamingItemId = null
        activeMeta = freshMeta
        eventStore = EventStore(appContext, meta.id)
        _state.update {
            it.copy(
                activeConversationId = meta.id,
                conversationId = meta.id,
                imageBaseUrl = "",
                imageSessionKey = "",
                draft = freshMeta.draft,
                messages = emptyList(),
                streamingText = "",
                streamingActive = false,
                screen = if (open && isLatestScreenRequest(screenRequest)) Screen.CHAT else it.screen,
                banner = null,
                error = null,
                executionStatus = null,
                sandboxStatus = null,
                // The previous conversation's socket says nothing about this one.
                connection = Connection.OFFLINE,
                contextWindow = 0,
                perTurnToken = 0,
                agentActionBusy = false,
                loadingHistory = true,
                conversationGone = false,
                agentProgress = null,
                upload = null,
            )
        }
        val cached = eventStore?.load(historyLimit).orEmpty()
        // A cursor without a cache means this device never stored the history: reload it all.
        if (cached.isEmpty() && lastServerTs > 0) {
            lastServerTs = 0
            updateProfile { latest ->
                latest.copy(
                    conversations = latest.conversations.map {
                        if (it.id == meta.id) it.copy(lastEventTs = 0) else it
                    },
                )
            }
        }
        seenMessages.clear()
        cached.forEach { seenMessages += fingerprint(it) }
        val storedCount = eventStore?.count() ?: 0
        _state.update { it.copy(messages = cached, moreHistoryAvailable = storedCount > cached.size) }
        // A delivered bubble left over from an earlier session is the same message as the
        // server's copy, so the cache alone must not show it twice.
        reconcileLocalEchoes()
        // The persisted count may predate this rule; the cached transcript is the truth.
        refreshActivityMeta()
        restoreOutbox()
        return updated
    }

    private suspend fun refreshActivityMeta() {
        val latest = _state.value.messages.lastOrNull { it.kind == MessageKind.ACTIVITY } ?: return
        touchMeta(latest)
    }

    private sealed interface EnsureResult {
        data class Ready(val conversation: AppConversation) : EnsureResult

        /** The server answered and the conversation is not there. */
        data object Gone : EnsureResult

        /** The server could not be reached; the conversation may well exist. */
        data object Offline : EnsureResult
    }

    private suspend fun ensureConversationStatus(current: TokenStore.Profile): EnsureResult {
        val fetched = fetchConversationStatus(current)
        if (fetched is ConversationFetch.Gone) {
            _state.update {
                it.copy(banner = "Percakapan ini tidak ada di server. Buat percakapan baru dari daftar.")
            }
            return EnsureResult.Gone
        }
        if (fetched !is ConversationFetch.Found) {
            // A failed request is not proof the conversation is missing. Keep the cache and
            // let the stream's backoff (and the network callback) retry.
            _state.update {
                it.copy(connection = Connection.OFFLINE, banner = "Tidak ada koneksi. Menyambung ulang…")
            }
            return EnsureResult.Offline
        }
        var conv = fetched.conversation
        if (conv.sandboxStatus == "PAUSED" || conv.sandboxStatus == "STARTING") {
            conv = resumeSandbox(current, conv)
        }
        conversation = conv
        adoptSandbox(current, conv)
        _state.update {
            it.copy(
                imageBaseUrl = conv.conversationUrl.orEmpty(),
                imageSessionKey = conv.sessionApiKey.orEmpty(),
                sandboxStatus = conv.sandboxStatus,
                executionStatus = conv.executionStatus ?: it.executionStatus,
                subtitle = when (conv.sandboxStatus) {
                    "RUNNING" -> "agen otonom"
                    "PAUSED" -> "sandbox dijeda, menyambung…"
                    "STARTING" -> "menyiapkan sandbox…"
                    else -> conv.sandboxStatus?.lowercase() ?: "agen otonom"
                },
            )
        }
        return EnsureResult.Ready(conv)
    }

    private suspend fun ensureConversation(current: TokenStore.Profile): AppConversation? =
        (ensureConversationStatus(current) as? EnsureResult.Ready)?.conversation

    /** Adopts the server-assigned conversation id when it differs from ours. */
    private fun adoptSandbox(current: TokenStore.Profile, conv: AppConversation) {
        val meta = activeMeta ?: return
        // The conversation may have been switched away from while this call was in flight.
        if (meta.id != conv.id && meta.id != current.activeConversationId) return
        if (conv.id != meta.id) {
            val renamed = meta.copy(id = conv.id)
            activeMeta = renamed
            eventStore = EventStore(appContext, conv.id)
            scope.launch { outbox?.reassign(meta.id, conv.id) }
            updateProfile { latest ->
                latest.copy(
                    conversations = latest.conversations.map { if (it.id == meta.id) renamed else it },
                    activeConversationId = conv.id,
                )
            }
            _state.update {
                it.copy(
                    activeConversationId = conv.id,
                    conversationId = conv.id,
                    conversations = it.conversations.map { c -> if (c.id == meta.id) renamed else c },
                )
            }
        }
    }

    private sealed interface ConversationFetch {
        data class Found(val conversation: AppConversation) : ConversationFetch

        data object Gone : ConversationFetch

        data object Offline : ConversationFetch
    }

    private suspend fun fetchConversationStatus(current: TokenStore.Profile): ConversationFetch {
        val id = conversation?.id ?: activeMeta?.id ?: return ConversationFetch.Gone
        return when (val result = api.conversations(current.token, id)) {
            is ApiResult.Ok -> {
                val conv = result.value.firstOrNull()
                // Only an empty server answer proves the conversation is gone; a network
                // failure must not offer a new session.
                if (conv == null) {
                    _state.update { it.copy(conversationGone = true) }
                    ConversationFetch.Gone
                } else {
                    ConversationFetch.Found(conv)
                }
            }
            ApiResult.Unauthorized -> {
                expiredSession(current)
                ConversationFetch.Offline
            }
            is ApiResult.Http -> {
                noteRest(false)
                noteRateLimit(result)
                ConversationFetch.Offline
            }
            is ApiResult.Network -> {
                noteRest(false)
                ConversationFetch.Offline
            }
            else -> ConversationFetch.Offline
        }
    }

    private suspend fun fetchConversation(current: TokenStore.Profile): AppConversation? =
        (fetchConversationStatus(current) as? ConversationFetch.Found)?.conversation

    /**
     * A single 401 can be a server hiccup, and wiping the token costs the user a manual login.
     * The identity endpoint decides: only a second 401 signs the account out.
     */
    private suspend fun expiredSession(current: TokenStore.Profile?): Boolean {
        val token = current?.token ?: profile?.token
        if (token == null) {
            logout(expired = true)
            return true
        }
        return if (api.me(token) is ApiResult.Unauthorized) {
            logout(expired = true)
            true
        } else {
            _state.update { it.copy(banner = "Server menolak sesi sementara. Mencoba lagi sebentar lagi.") }
            false
        }
    }

    private suspend fun refreshConversation(current: TokenStore.Profile) {
        val conv = fetchConversation(current) ?: return
        conversation = conv
        _state.update {
            it.copy(
                sandboxStatus = conv.sandboxStatus,
                executionStatus = conv.executionStatus ?: it.executionStatus,
            )
        }
        updateActiveMetaStatus(conv.executionStatus, conv.sandboxStatus)
        conv.executionStatus?.let { status ->
            AgentRun.phaseForStatus(status)?.let { phase -> updateAgentProgress(phase) }
        }
    }

    private suspend fun awaitStartTask(
        current: TokenStore.Profile,
        taskId: String,
        timeoutMs: Long = 240_000,
    ): StartTask? {
        val deadline = clock() + timeoutMs
        while (clock() < deadline) {
            currentCoroutineContext().ensureActive()
            delay(1500)
            when (val result = api.startTask(current.token, taskId)) {
                is ApiResult.Ok -> {
                    val task = result.value.firstOrNull() ?: continue
                    when (task.status) {
                        "READY" -> return task
                        "ERROR" -> {
                            _state.update { it.copy(banner = task.detail ?: "Sandbox gagal disiapkan.") }
                            return null
                        }
                        else -> {
                            val stage = task.status.lowercase().replace('_', ' ')
                            _state.update {
                                it.copy(
                                    subtitle = "menyiapkan $stage…",
                                    banner = "Menyiapkan percakapan: $stage…",
                                )
                            }
                        }
                    }
                }
                ApiResult.Unauthorized -> {
                    expiredSession(current)
                    return null
                }
                else -> Unit
            }
        }
        _state.update { it.copy(banner = "Waktu penyiapan sandbox habis. Coba lagi.") }
        return null
    }

    private suspend fun wakeSandboxIfNeeded(current: TokenStore.Profile, conv: AppConversation): AppConversation {
        val needsWake = conv.sandboxStatus == "PAUSED" ||
            conv.sandboxStatus == "STARTING" ||
            conv.conversationUrl.isNullOrBlank()
        return if (needsWake) resumeSandbox(current, conv) else conv
    }

    private suspend fun resumeSandbox(current: TokenStore.Profile, conv: AppConversation): AppConversation {
        val sandboxId = conv.sandboxId
        if (sandboxId == null) {
            _state.update { it.copy(banner = "Sandbox tidak tersedia untuk dilanjutkan.") }
            return conv
        }
        _state.update { it.copy(subtitle = "melanjutkan sandbox…") }
        when (val result = api.resumeSandbox(current.token, sandboxId)) {
            ApiResult.Unauthorized -> {
                expiredSession(current)
                return conv
            }
            is ApiResult.Http -> {
                _state.update { it.copy(banner = "Gagal melanjutkan sandbox (HTTP ${result.code}).") }
                return conv
            }
            is ApiResult.Network -> {
                _state.update { it.copy(banner = "Tidak ada koneksi saat melanjutkan sandbox.") }
                return conv
            }
            else -> Unit
        }
        repeat(20) {
            currentCoroutineContext().ensureActive()
            if (!isCurrent(conv.id)) return conv
            delay(1500)
            // An offline fetch must not burn the whole resume budget; the stream retries later.
            val refreshed = fetchConversation(current) ?: return conv
            if (refreshed.sandboxStatus == "RUNNING") return refreshed
        }
        return fetchConversation(current) ?: conv
    }

    private suspend fun syncEvents(current: TokenStore.Profile, conv: AppConversation, notify: Boolean = false) {
        if (!isCurrent(conv.id)) return
        val store = eventStore ?: return
        val since = if (lastServerTs > 0) lastServerTs - 1000 else null
        val backfill = since == null
        // A backfill walks every page back, but each page is shown the moment it arrives:
        // the screen fills after the first round trip instead of after the last one.
        val pageBudget = if (backfill) MAX_HISTORY_PAGES else INCREMENTAL_PAGES
        var pageId: String? = null
        var pages = 0
        var newest = 0L
        while (pages < pageBudget) {
            when (val result = api.events(current.token, conv.id, since, pageId = pageId)) {
                is ApiResult.Ok -> {
                    noteRest(true)
                    // The answer may land after the user opened another conversation.
                    if (!isCurrent(conv.id)) return
                    pages++
                    // During a backfill the cursor only moves once the walk completes,
                    // otherwise an interrupted load would skip the older pages forever.
                    val added = ingestPage(
                        result.value.items,
                        store,
                        conv.id,
                        notify,
                        advanceCursor = !backfill,
                    )
                    if (backfill) {
                        result.value.items.forEach { newest = maxOf(newest, eventTimestamp(it)) }
                        if (added > 0) _state.update { it.copy(loadingHistory = false) }
                    }
                    pageId = result.value.nextPageId
                    if (pageId == null) {
                        if (backfill && newest > 0) advanceServerCursor(newest)
                        return
                    }
                }
                ApiResult.Unauthorized -> {
                    expiredSession(current)
                    return
                }
                is ApiResult.Http -> {
                    if (RateLimitParser.isRateLimited(result)) {
                        noteRateLimit(result)
                    } else {
                        _state.update { it.copy(banner = "Sinkronisasi tertunda (HTTP ${result.code}).") }
                    }
                    return
                }
                is ApiResult.Network -> {
                    noteRest(false)
                    _state.update { it.copy(banner = "Sinkronisasi tertunda (jaringan).") }
                    return
                }
                else -> {
                    _state.update { it.copy(banner = "Sinkronisasi tertunda (data tidak dikenal).") }
                    return
                }
            }
        }
        if (backfill && newest > 0) advanceServerCursor(newest)
    }

    /** Same parser as the mapper: the server also emits naive UTC timestamps. */
    private fun eventTimestamp(event: JsonObject): Long = event["timestamp"]?.jsonPrimitive?.contentOrNull
        ?.let(EventMapper::parseTimestamp) ?: 0L

    /** Maps and stores one event; returns every visible row it produced. */
    private suspend fun ingest(
        event: JsonObject,
        store: EventStore,
        convId: String,
        notify: Boolean,
        advanceCursor: Boolean = true,
    ): List<ChatMessage> {
        if (!isCurrent(convId)) return emptyList()
        return when (val mapped = EventMapper.map(event)) {
            is EventMapper.Mapped.Message -> ingestMessage(mapped, store, convId, notify, advanceCursor)
            is EventMapper.Mapped.Activity -> {
                val tool = event.str("tool_name")
                updateAgentProgress(
                    phase = AgentRunPhase.TOOL,
                    activity = AgentRun.humanizeActivity(tool, mapped.label),
                    tool = tool.orEmpty(),
                )
                storeRow(
                    ChatMessage(
                        id = mapped.id,
                        text = mapped.label,
                        mine = false,
                        timestampMs = mapped.timestampMs,
                        kind = MessageKind.ACTIVITY,
                        detail = mapped.detail,
                    ),
                    store,
                    convId,
                    advanceCursor,
                )
            }
            is EventMapper.Mapped.Thinking -> {
                updateAgentProgress(
                    phase = AgentRunPhase.THINKING,
                    activity = mapped.text.lineSequence().firstOrNull()?.take(AGENT_ACTIVITY_MAX).orEmpty(),
                )
                storeRow(
                    ChatMessage(
                        id = mapped.id,
                        text = mapped.text,
                        mine = false,
                        timestampMs = mapped.timestampMs,
                        kind = MessageKind.THINKING,
                    ),
                    store,
                    convId,
                    advanceCursor,
                )
            }
            is EventMapper.Mapped.TaskList -> storeRow(
                ChatMessage(
                    id = mapped.id,
                    text = "",
                    mine = false,
                    timestampMs = mapped.timestampMs,
                    kind = MessageKind.TASKS,
                    tasks = mapped.tasks,
                ),
                store,
                convId,
                advanceCursor,
            )
            is EventMapper.Mapped.Status -> {
                _state.update { state ->
                    state.copy(
                        executionStatus = mapped.label ?: state.executionStatus,
                        contextWindow = mapped.contextWindow ?: state.contextWindow,
                        perTurnToken = mapped.perTurnToken ?: state.perTurnToken,
                    )
                }
                updateActiveMetaStatus(mapped.label)
                mapped.label?.let { status ->
                    AgentRun.phaseForStatus(status)?.let { phase -> updateAgentProgress(phase) }
                }
                emptyList()
            }
            EventMapper.Mapped.Ignored -> emptyList()
        }
    }

    private suspend fun ingestMessage(
        mapped: EventMapper.Mapped.Message,
        store: EventStore,
        convId: String,
        notify: Boolean,
        advanceCursor: Boolean,
    ): List<ChatMessage> {
        // Only a copy the server attributes to us replaces the optimistic bubble. An
        // agent message that merely repeats our words must never delete it; the
        // timestamp rule above covers the rare echo the server mislabels.
        if (mapped.mine) dropLocalEcho(mapped.text)
        if (isDuplicateEcho(mapped.text)) return emptyList()

        val out = ArrayList<ChatMessage>(2)
        if (mapped.reasoning.isNotBlank()) {
            // One event can carry both the answer and its reasoning. The web UI shows
            // both, so keep them as separate rows with a stable derived id.
            val thinking = ChatMessage(
                id = "${mapped.id}-thinking",
                text = mapped.reasoning,
                mine = false,
                timestampMs = mapped.timestampMs,
                kind = MessageKind.THINKING,
            )
            if (isCurrent(convId) && store.upsert(thinking)) out += thinking
        }
        return appendMessage(mapped, store, convId, notify, advanceCursor, out)
    }

    private suspend fun appendMessage(
        mapped: EventMapper.Mapped.Message,
        store: EventStore,
        convId: String,
        notify: Boolean,
        advanceCursor: Boolean,
        out: MutableList<ChatMessage>,
    ): List<ChatMessage> {
        val message = ChatMessage(
            id = mapped.id,
            text = mapped.text,
            mine = mapped.mine,
            timestampMs = mapped.timestampMs,
            images = mapped.images,
        )
        if (!isCurrent(convId)) return out
        // The same message can arrive twice with different event ids (socket plus
        // REST catch-up). Text, author and server timestamp identify it exactly.
        if (!seenMessages.add(fingerprint(message))) return out
        // Mark the cursor pending here; the page/burst flushes it once instead of sealing
        // the whole profile per event.
        if (advanceCursor) advanceServerCursor(mapped.timestampMs, persist = false)
        if (!store.upsert(message)) return out
        if (notify && !mapped.mine) agentReplies.tryEmit(message)
        out += message
        return out
    }

    private suspend fun storeRow(
        message: ChatMessage,
        store: EventStore,
        convId: String,
        advanceCursor: Boolean,
    ): List<ChatMessage> {
        if (!isCurrent(convId)) return emptyList()
        if (advanceCursor) advanceServerCursor(message.timestampMs, persist = false)
        return if (store.upsert(message)) listOf(message) else emptyList()
    }

    private suspend fun ingestPage(
        events: List<JsonObject>,
        store: EventStore,
        convId: String,
        notify: Boolean,
        advanceCursor: Boolean,
    ): Int {
        val fresh = ArrayList<ChatMessage>(events.size)
        try {
            // Advance the cursor as events are read; the finally block seals it once per page.
            events.forEach { fresh += ingest(it, store, convId, notify, advanceCursor) }
        } finally {
            // A page that dies halfway still moved the cursor; leaving it unsaved would refetch
            // the same events forever on the next start.
            if (advanceCursor) flushCursor()
        }
        publishAll(fresh)
        // Meta must see the whole page: counting a run while its earlier events were still
        // unpublished made the list say "1 aktivitas" for a chip that showed five.
        fresh.sortedBy { it.timestampMs }.forEach { touchMeta(it) }
        reconcileLocalEchoes()
        return fresh.size
    }

    /**
     * Drops every delivered optimistic bubble whose text the server already sent back. Ingest
     * removes it when the echo is recognised, but a bubble restored from the cache, or one
     * written to a store created before the conversation id was adopted, survives that check
     * and would sit next to the server copy as a duplicate.
     */
    private suspend fun reconcileLocalEchoes() {
        val messages = _state.value.messages
        // Text alone is not proof: an agent message with the same text must never delete a
        // sent bubble. The shared rule also requires the server copy to be recent.
        val stale = EchoRules.staleLocalCopies(messages)
        if (stale.isEmpty()) return
        val ids = stale.mapTo(HashSet()) { it.id }
        stale.forEach { eventStore?.remove(it.id) }
        _state.update { state -> state.copy(messages = state.messages.filterNot { it.id in ids }) }
    }

    private fun currentSession(): SessionIdentity? = profile?.let { SessionIdentity(sessionEpoch.get(), it.profileId) }

    private fun isCurrentSession(session: SessionIdentity): Boolean =
        sessionEpoch.get() == session.epoch && profile?.profileId == session.profileId

    /**
     * Reads the live profile, so concurrent writers cannot resurrect stale fields. A background
     * writer must pass the session it started with; once login/logout changes the epoch, its
     * result is discarded instead of being written over the new account.
     */
    private fun updateProfile(
        expected: SessionIdentity? = null,
        transform: (TokenStore.Profile) -> TokenStore.Profile,
    ) {
        synchronized(this) {
            val current = profile ?: return
            if (expected != null && !isCurrentSession(expected)) return
            val updated = transform(current)
            if (updated == current) return
            profile = updated
            tokens.save(updated)
        }
    }

    private fun launchListSync(current: TokenStore.Profile, source: RefreshSource) {
        val session = currentSession() ?: return
        listSyncJob?.cancel()
        listSyncJob = scope.launch {
            runCatching { syncConversationList(current, source, session) }
        }
    }

    internal fun pulseCursorForTest(): Long = pulseCursor

    internal fun serverSeenCountForTest(): Int = profile?.conversations?.count { it.serverSeen } ?: 0
    internal fun isPulseRunningForTest(): Boolean = pulseJob?.isActive == true
    internal fun pulseSyncCountForTest(): Int = pulseSyncCount.get()

    private fun publish(message: ChatMessage) = publishAll(listOf(message))

    /**
     * Streaming, polling and paged history all feed this list, so it is ordered by time
     * instead of arrival. Sorting once per batch keeps a 2 000-event backfill cheap.
     */
    private fun publishAll(newMessages: List<ChatMessage>) {
        if (newMessages.isEmpty()) return
        _state.update { state ->
            val byId = LinkedHashMap<String, ChatMessage>(state.messages.size + newMessages.size)
            state.messages.forEach { byId[it.id] = it }
            newMessages.forEach { byId[it.id] = it }
            state.copy(messages = byId.values.sortedBy { it.timestampMs })
        }
    }

    /** Keeps the list row (title, preview, time, activity) current without a network call. */
    private suspend fun touchMeta(message: ChatMessage) {
        val meta = activeMeta ?: return
        val isActivity = message.kind == MessageKind.ACTIVITY
        val updatedMeta = meta.copy(
            title = metaTitle(meta, message),
            preview = metaPreview(meta, message),
            updatedAt = maxOf(meta.updatedAt, message.timestampMs),
            lastActivity = if (isActivity) message.text else meta.lastActivity,
            lastActivityDetail = if (isActivity) message.detail else meta.lastActivityDetail,
            lastActivityAt = if (isActivity) message.timestampMs else meta.lastActivityAt,
            activityCount = metaActivityCount(meta, message),
            lastReplyAt = if (message.kind == MessageKind.TEXT && !message.mine) {
                maxOf(meta.lastReplyAt, message.timestampMs)
            } else {
                meta.lastReplyAt
            },
            lastReadAt = maxOf(meta.lastReadAt, message.timestampMs),
            unread = false,
        )
        if (updatedMeta == meta) return
        activeMeta = updatedMeta
        _state.update { state ->
            state.copy(
                conversations = sortConversations(
                    state.conversations.map { if (it.id == updatedMeta.id) updatedMeta else it },
                ),
            )
        }
        // The list row must feel instant, but a backfill would otherwise write the whole
        // encrypted profile once per message.
        metaPersistJob?.cancel()
        metaPersistJob = scope.launch {
            delay(META_SAVE_MS)
            persistMeta(updatedMeta, row = true)
        }
    }

    private fun metaPreview(meta: ConversationMeta, message: ChatMessage): String = when {
        message.kind == MessageKind.ACTIVITY ||
            message.kind == MessageKind.THINKING ||
            message.kind == MessageKind.TASKS -> meta.preview
        message.text.isNotBlank() -> message.text.replace('\n', ' ').take(80)
        message.images.isNotEmpty() -> appContext.getString(R.string.preview_image)
        else -> meta.preview
    }

    private fun metaTitle(meta: ConversationMeta, message: ChatMessage): String {
        val canRename = meta.customTitle == null && meta.title == DEFAULT_TITLE
        return if (canRename && message.mine && message.text.isNotBlank()) {
            message.text.replace('\n', ' ').take(40)
        } else {
            meta.title
        }
    }

    private fun metaActivityCount(meta: ConversationMeta, message: ChatMessage): Int {
        if (message.kind != MessageKind.ACTIVITY) return meta.activityCount
        val messages = _state.value.messages
        // Only the newest activity run is shown in the list. Older runs must not overwrite it
        // when a page is ingested newest-first.
        val latest = messages.lastOrNull { it.kind == MessageKind.ACTIVITY } ?: return meta.activityCount
        if (latest.id != message.id) return meta.activityCount
        return activityRunCount(messages, latest.id)
    }

    /** Counts the activity messages in one transcript run, skipping hidden reasoning. */
    private fun activityRunCount(messages: List<ChatMessage>, id: String): Int {
        val index = messages.indexOfFirst { it.id == id }
        if (index < 0) return 1
        var start = index
        while (start > 0 && messages[start - 1].kind.isActivityRunPart()) start--
        var end = index
        while (end + 1 < messages.size && messages[end + 1].kind.isActivityRunPart()) end++
        return messages.subList(start, end + 1).count { it.kind == MessageKind.ACTIVITY }
    }

    private fun MessageKind.isActivityRunPart(): Boolean = this == MessageKind.ACTIVITY || this == MessageKind.THINKING

    private sealed interface ContentBuild {
        data class Ok(val parts: List<ContentPart>) : ContentBuild
        data class Failed(val reason: String) : ContentBuild
    }

    private suspend fun buildContent(
        conversationId: String,
        text: String,
        attachments: List<OutgoingAttachment>,
    ): ContentBuild {
        val parts = mutableListOf<ContentPart>()
        if (text.isNotBlank()) parts += TextPart(text)
        val images = attachments.filter { it.isImage }
        if (images.isNotEmpty()) parts += ImagePart(images.map(::dataUri))
        val files = attachments.filterNot { it.isImage }
        if (files.isNotEmpty()) {
            val active = conversation?.takeIf { it.id == conversationId }
            val url = active?.conversationUrl.orEmpty()
            val key = active?.sessionApiKey.orEmpty()
            if (url.isBlank() || key.isBlank()) {
                return ContentBuild.Failed("Lampiran berkas belum siap: sesi agen tidak tersedia.")
            }
            val paths = uploadAll(url, key, files).getOrElse {
                return ContentBuild.Failed(it.message ?: "Lampiran gagal diunggah.")
            }
            parts += TextPart("Berkas: " + paths.joinToString("\n"))
        }
        if (parts.isEmpty()) return ContentBuild.Failed("Tidak ada isi pesan untuk dikirim.")
        return ContentBuild.Ok(parts)
    }

    private suspend fun workspaceOrFailure(url: String, key: String): Result<String> =
        when (val result = api.workspace(url, key)) {
            is ApiResult.Ok -> Result.success(result.value)
            else -> Result.failure(IllegalStateException(workspaceError(result)))
        }

    private fun workspaceError(result: ApiResult<*>): String = when (result) {
        ApiResult.Unauthorized -> "Sesi agen kedaluwarsa."
        is ApiResult.Http -> "Gagal membaca workspace agen (HTTP ${result.code})."
        is ApiResult.Network -> "Tidak ada koneksi ke workspace agen."
        else -> "Workspace agen tidak dikenali."
    }

    private suspend fun uploadAll(url: String, key: String, files: List<OutgoingAttachment>): Result<List<String>> {
        val workspace = workspaceOrFailure(url, key).getOrElse { return Result.failure(it) }
        val paths = mutableListOf<String>()
        try {
            files.forEachIndexed { index, file ->
                if (uploadCancelled.get()) {
                    return Result.failure(IllegalStateException(UPLOAD_CANCELLED_REASON))
                }
                val safeName = safeFileName(file.name)
                val path = workspace.trimEnd('/') + "/" + safeName
                publishUpload(file, index, files.size, 0L, file.size.toLong())
                val result = api.uploadFile(
                    conversationUrl = url,
                    sessionKey = key,
                    path = path,
                    fileName = safeName,
                    mimeType = file.mimeType,
                    bytes = file.bytes,
                    onProgress = { sent, total -> publishUpload(file, index, files.size, sent, total) },
                    isCancelled = { uploadCancelled.get() },
                )
                when (result) {
                    is ApiResult.Ok -> paths += path
                    else -> return Result.failure(
                        IllegalStateException(
                            if (uploadCancelled.get()) UPLOAD_CANCELLED_REASON else uploadError(file, result),
                        ),
                    )
                }
            }
        } finally {
            _state.update { it.copy(upload = null) }
        }
        return Result.success(paths)
    }

    private fun publishUpload(file: OutgoingAttachment, index: Int, count: Int, sent: Long, total: Long) {
        _state.update { state ->
            state.copy(
                upload = UploadProgress(
                    fileName = file.name,
                    fileIndex = index + 1,
                    fileCount = count,
                    bytesSent = sent,
                    bytesTotal = total,
                    cancelling = uploadCancelled.get(),
                ),
            )
        }
    }

    private fun uploadError(file: OutgoingAttachment, result: ApiResult<*>): String = when (result) {
        ApiResult.Unauthorized -> "Sesi agen kedaluwarsa saat mengunggah berkas."
        is ApiResult.Http -> "Gagal mengunggah ${file.name} (HTTP ${result.code})."
        is ApiResult.Network -> "Tidak ada koneksi saat mengunggah ${file.name}."
        else -> "Balasan unggah tidak dikenali."
    }

    private fun dataUri(attachment: OutgoingAttachment): String = "data:${attachment.mimeType};base64," +
        Base64.encodeToString(attachment.bytes, Base64.NO_WRAP)

    private fun safeFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.', '_')
            .take(80)
        return base.ifBlank { "lampiran" }
    }

    private suspend fun updateMessage(message: ChatMessage) {
        // The echo can land before the send call returns and drop the optimistic bubble.
        // Re-inserting it here would bring the duplicate back, so a vanished message stays gone.
        if (_state.value.messages.none { it.id == message.id }) return
        eventStore?.upsert(message)
        publish(message)
    }

    @Suppress("CyclomaticComplexMethod", "NestedBlockDepth", "ReturnCount")
    private suspend fun deliver(
        current: TokenStore.Profile,
        message: ChatMessage,
        attachments: List<OutgoingAttachment> = emptyList(),
        text: String = message.text,
        checkDuplicates: Boolean = false,
    ) {
        var attempt = 0
        val owningConversation = conversation?.id ?: activeMeta?.id ?: return
        if (!isCurrent(owningConversation)) return
        // A restored outbox entry whose server copy is already in the transcript must not be
        // sent again: that is exactly the duplicate an idempotency key protects against.
        if (checkDuplicates && alreadyDelivered(message, text, owningConversation)) {
            markSent(current, message)
            return
        }
        uploadCancelled.set(false)
        while (true) {
            if (!isCurrent(owningConversation)) return
            val conversationId = conversation?.id ?: activeMeta?.id ?: return
            updateMessage(message.copy(state = SendState.SENDING, failure = ""))
            val content = when (val built = buildContent(conversationId, text, attachments)) {
                is ContentBuild.Ok -> built.parts
                is ContentBuild.Failed -> {
                    fail(message, built.reason)
                    return
                }
            }
            when (val result = api.sendMessage(current.token, conversationId, content, message.clientId)) {
                is ApiResult.Ok -> {
                    if (result.value.success) {
                        markSent(current, message)
                        return
                    }
                    fail(message, "Server menolak pesan: ${result.value.message ?: "tanpa alasan"}")
                    return
                }
                ApiResult.Unauthorized -> {
                    expiredSession(current)
                    markPending(message, "Sesi ditolak sementara. Pesan akan dicoba lagi.")
                    return
                }
                is ApiResult.Http -> {
                    if (RateLimitParser.isRateLimited(result)) {
                        val info = RateLimitParser.parse(result, clock())
                        _state.update { it.copy(rateLimit = info) }
                        fail(message, info.message, retryAt = info.resetAtMs ?: info.retryAfterMs?.let { clock() + it })
                        return
                    }
                    if (result.code == 409 && attempt < 3) {
                        attempt++
                        conversation = ensureConversation(current)
                        continue
                    }
                    if (result.code == 410) {
                        val reason = "Percakapan ini sudah tidak ada di server. Buat sesi baru."
                        fail(message, reason)
                        _state.update { it.copy(banner = reason, conversationGone = true) }
                        return
                    }
                    fail(message, "Pesan gagal dikirim (HTTP ${result.code}).")
                    return
                }
                is ApiResult.Network -> {
                    noteRest(false)
                    markPending(message, "Tidak ada koneksi. Pesan akan dikirim ulang otomatis.")
                    return
                }
                else -> {
                    fail(message, "Balasan server tidak dikenali.")
                    return
                }
            }
        }
    }

    /** Confirms delivery locally, drops the outbox entry and lets the agent run continue. */
    private suspend fun markSent(current: TokenStore.Profile, message: ChatMessage) {
        outgoingAttachments.remove(message.id)
        outgoingText.remove(message.id)
        if (_state.value.messages.any { it.id == message.id }) {
            updateMessage(message.copy(state = SendState.SENT, failure = ""))
        } else {
            eventStore?.remove(message.id)
        }
        message.clientId?.let { outbox?.remove(it) }
        // A restored entry may already have its server copy in the transcript.
        reconcileLocalEchoes()
        val pending = outbox?.count() ?: 0
        touchMeta(message)
        noteRest(true)
        // The server accepted the message, but it has not said the agent started yet. Claiming
        // "running" here made the header say "berpikir…" before any agent event arrived.
        _state.update { it.copy(executionStatus = "queued", outboxPending = pending) }
        updateAgentProgress(AgentRunPhase.WAITING, activity = "Menunggu agen")
        scope.launch {
            conversation?.let { syncEvents(current, it, notify = !isAppForeground()) }
        }
    }

    /**
     * A transient failure leaves the message in the durable outbox and schedules an
     * exponential-backoff retry instead of asking the user to tap again.
     */
    private suspend fun markPending(message: ChatMessage, reason: String) {
        val clientId = message.clientId
        val entry = clientId?.let { id -> outbox?.load()?.firstOrNull { it.clientId == id } }
        val attempts = (entry?.attempts ?: 0) + 1
        val delayMs = outboxBackoff(attempts)
        if (entry != null) {
            outbox?.upsert(
                entry.copy(
                    attempts = attempts,
                    nextAttemptAt = clock() + delayMs,
                    lastError = reason,
                    terminal = false,
                ),
            )
        }
        if (_state.value.messages.any { it.id == message.id }) {
            updateMessage(message.copy(state = SendState.PENDING, failure = ""))
        }
        _state.update { it.copy(banner = reason, connection = Connection.OFFLINE) }
        scheduleOutboxRetry(delayMs)
    }

    private suspend fun fail(message: ChatMessage, reason: String, retryAt: Long? = null) {
        if (_state.value.messages.any { it.id == message.id }) {
            updateMessage(message.copy(state = SendState.FAILED, failure = reason))
        }
        message.clientId?.let { clientId ->
            val entry = outbox?.load()?.firstOrNull { it.clientId == clientId }
            if (entry != null) {
                outbox?.upsert(
                    entry.copy(
                        lastError = reason,
                        terminal = true,
                        nextAttemptAt = retryAt ?: 0,
                    ),
                )
            }
        }
        _state.update { it.copy(error = reason) }
    }

    /** Outbox retries back off further than an inline retry: minutes, not seconds. */
    private fun outboxBackoff(attempt: Int): Long =
        (INITIAL_OUTBOX_BACKOFF_MS shl (attempt - 1).coerceIn(0, MAX_BACKOFF_SHIFT))
            .coerceAtMost(MAX_OUTBOX_BACKOFF_MS)

    /**
     * Keeps the composer text per conversation, so changing screens loses nothing.
     * The owner is captured here, not when the write happens: leaving the chat within the
     * debounce window used to save the text onto whichever conversation was open by then.
     */
    fun setDraft(text: String) {
        val ownerId = activeMeta?.id ?: return
        if (_state.value.draft == text) return
        _state.update { it.copy(draft = text) }
        pendingDraft = ownerId to text
        draftSaveJob?.cancel()
        draftSaveJob = scope.launch {
            delay(DRAFT_SAVE_MS)
            flushPendingDraft()
        }
    }

    /** Writes a debounced draft right away, so switching screens cannot strand it. */
    private fun flushPendingDraft() {
        val pending = pendingDraft ?: return
        pendingDraft = null
        draftSaveJob?.cancel()
        draftSaveJob = null
        persistDraft(pending.first, pending.second)
    }

    private fun clearDraft() {
        pendingDraft = null
        draftSaveJob?.cancel()
        draftSaveJob = null
        val ownerId = activeMeta?.id
        if (!_state.value.draft.isEmpty()) _state.update { it.copy(draft = "") }
        if (ownerId != null) persistDraft(ownerId, "")
    }

    private fun persistDraft(conversationId: String, text: String) {
        val meta = profile?.conversations?.firstOrNull { it.id == conversationId } ?: return
        if (meta.draft == text) return
        val updated = meta.copy(draft = text)
        if (activeMeta?.id == conversationId) activeMeta = updated
        updateProfile { current ->
            current.copy(
                conversations = current.conversations.map { if (it.id == updated.id) updated else it },
            )
        }
        _state.update { current ->
            current.copy(
                conversations = current.conversations.map { if (it.id == updated.id) updated else it },
            )
        }
    }

    private fun profileKey(profile: TokenStore.Profile): String = profile.profileId.ifBlank { profile.userId }

    /** Writes (or refreshes) the durable outbox entry for a message. */
    private suspend fun persistOutbox(
        message: ChatMessage,
        conversationId: String,
        text: String,
        hadAttachments: Boolean,
        resetAttempts: Boolean,
    ) {
        val clientId = message.clientId ?: return
        val store = outbox ?: return
        val previous = store.load().firstOrNull { it.clientId == clientId }
        store.upsert(
            OutboxEntry(
                clientId = clientId,
                conversationId = conversationId,
                text = text,
                createdAt = previous?.createdAt ?: message.timestampMs,
                attempts = if (resetAttempts) 0 else previous?.attempts ?: 0,
                nextAttemptAt = if (resetAttempts) 0 else previous?.nextAttemptAt ?: 0,
                lastError = "",
                hadAttachments = hadAttachments,
                terminal = false,
            ),
        )
        val pending = store.count()
        _state.update { it.copy(outboxPending = pending) }
    }

    /**
     * Surfaces pending outbox entries for the active conversation after a start, a restart or
     * a switch. A cached bubble with no outbox entry was interrupted mid-send and becomes a
     * failed, retryable message instead of looking like it is still on its way.
     */
    @Suppress("CyclomaticComplexMethod")
    private suspend fun restoreOutbox() {
        val store = outbox ?: return
        val conversationId = activeMeta?.id ?: return
        val all = store.load()
        val entries = all.filter { it.conversationId == conversationId }
        val outboxIds = entries.mapTo(HashSet()) { it.clientId }
        val restored = ArrayList<ChatMessage>(entries.size)
        entries.forEach { entry ->
            val existing = _state.value.messages.firstOrNull { it.clientId == entry.clientId }
            val failed = entry.hadAttachments || entry.terminal
            val failure = when {
                entry.hadAttachments ->
                    "Lampiran tidak dapat dipulihkan setelah aplikasi ditutup. Kirim ulang dengan lampiran."
                entry.terminal -> entry.lastError.ifBlank { "Pesan gagal dikirim." }
                else -> ""
            }
            val state = if (failed) SendState.FAILED else SendState.PENDING
            val base = existing ?: ChatMessage(
                id = "local-${entry.clientId}",
                text = entry.text,
                mine = true,
                timestampMs = entry.createdAt,
                clientId = entry.clientId,
            )
            val message = base.copy(state = state, failure = failure)
            if (existing == null) {
                eventStore?.upsert(message)
                restored += message
            } else {
                updateMessage(message)
            }
        }
        val interrupted = _state.value.messages.filter {
            it.mine && it.clientId != null && it.state != SendState.SENT && it.clientId !in outboxIds
        }
        interrupted.forEach {
            updateMessage(it.copy(state = SendState.FAILED, failure = "Pengiriman terputus. Ketuk untuk mencoba lagi."))
        }
        if (restored.isNotEmpty()) publishAll(restored)
        // Re-read after the loop: a send may have written its entry while the snapshot was read.
        _state.update { it.copy(outboxPending = store.load().count { entry -> !entry.terminal }) }
    }

    /** Queues a flush without blocking the caller; concurrent requests collapse into one run. */
    internal fun flushOutbox() {
        if (outboxFlushJob?.isActive == true) return
        outboxFlushJob = scope.launch { runCatching { flushOutboxNow() } }
    }

    /**
     * Replays every pending entry of the active conversation that is due. Entries for other
     * conversations stay on disk until that conversation is activated.
     */
    private suspend fun flushOutboxNow() {
        outboxLock.withLock {
            val store = outbox ?: return
            val current = profile ?: return
            val conversationId = conversation?.id ?: activeMeta?.id ?: return
            if (conversation == null) return
            store.load()
                .filter { it.conversationId == conversationId }
                // The backoff controls when a retry is scheduled; any explicit flush (network
                // returned, app start) may run immediately.
                .filter { !it.terminal && !it.hadAttachments }
                .forEach { entry ->
                    if (!networkAvailable || !isCurrent(conversationId)) return@forEach
                    val message = _state.value.messages.firstOrNull { it.clientId == entry.clientId }
                        ?: ChatMessage(
                            id = "local-${entry.clientId}",
                            text = entry.text,
                            mine = true,
                            timestampMs = entry.createdAt,
                            state = SendState.PENDING,
                            clientId = entry.clientId,
                        ).also {
                            eventStore?.upsert(it)
                            publish(it)
                        }
                    deliver(current, message, emptyList(), entry.text, checkDuplicates = true)
                }
            val pending = store.load().count { !it.terminal }
            _state.update { it.copy(outboxPending = pending) }
        }
    }

    private fun scheduleOutboxRetry(delayMs: Long) {
        outboxRetryJob?.cancel()
        outboxRetryJob = scope.launch {
            delay(delayMs.coerceAtLeast(1_000L))
            flushOutbox()
        }
    }

    /** A restored entry whose server copy already exists must not be sent a second time. */
    private fun alreadyDelivered(message: ChatMessage, text: String, conversationId: String): Boolean {
        if (message.clientId == null || activeMeta?.id != conversationId) return false
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return _state.value.messages.any { candidate ->
            if (candidate.id.startsWith("local-") || candidate.text.trim() != trimmed) return@any false
            // Our own copy may be labelled user or agent; the agent window is tighter because
            // the agent can genuinely repeat the same words.
            val window = if (candidate.mine) ECHO_WINDOW_MS else ECHO_COPY_WINDOW_MS
            candidate.timestampMs >= message.timestampMs - window &&
                candidate.timestampMs <= message.timestampMs + ECHO_WINDOW_MS
        }
    }

    /**
     * Publishes a typed phase for the Agent Run cockpit. A terminal phase is not republished,
     * so a poll that keeps reporting "finished" cannot reset the completed run's elapsed time.
     */
    private fun updateAgentProgress(
        phase: AgentRunPhase,
        activity: String? = null,
        tool: String? = null,
        failure: String = "",
    ) {
        val now = clock()
        _state.update { state ->
            val previous = state.agentProgress
            if (previous?.phase == phase && (phase == AgentRunPhase.DONE || phase == AgentRunPhase.FAILED)) {
                return@update state
            }
            val started = if (previous == null || !previous.active) now else previous.startedAtMs
            val steps = if (phase == AgentRunPhase.TOOL && previous?.phase != AgentRunPhase.TOOL) {
                (previous?.steps ?: 0) + 1
            } else {
                previous?.steps ?: 0
            }
            state.copy(
                // Keep the header and the cockpit on the same fact. A tool event after a
                // stale "error" status must not leave the header saying "ada masalah".
                executionStatus = AgentRun.statusForPhase(phase),
                agentProgress = AgentProgress(
                    phase = phase,
                    activity = activity ?: previous?.activity.orEmpty(),
                    tool = tool ?: previous?.tool.orEmpty(),
                    startedAtMs = started,
                    updatedAtMs = now,
                    elapsedMs = (now - started).coerceAtLeast(0),
                    steps = steps,
                    failure = failure,
                ),
            )
        }
        updateActiveMetaStatus(AgentRun.statusForPhase(phase))
    }

    private fun registerNetworkMonitor() {
        if (networkCallback != null) return
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onNetworkAvailable()

            override fun onLost(network: Network) = Unit
        }
        if (runCatching { manager.registerDefaultNetworkCallback(callback) }.isSuccess) {
            networkCallback = callback
        }
    }

    /** Called by the platform callback and by tests when a usable network appears. */
    internal fun onNetworkAvailable() {
        networkAvailable = true
        val current = profile ?: return
        scope.launch {
            if (conversation == null) {
                activeMeta?.let { activate(current, it, open = false) }
            }
            flushOutboxNow()
        }
    }

    internal fun onNetworkLost() {
        networkAvailable = false
        noteRest(false)
        _state.update { it.copy(connection = Connection.OFFLINE) }
    }

    /**
     * "Offline" means nothing can reach the server. The socket dropping is not enough: polling
     * keeps delivering replies, so reporting offline while messages arrive would be a lie.
     */
    private fun noteRest(healthy: Boolean) {
        if (_state.value.restHealthy != healthy) _state.update { it.copy(restHealthy = healthy) }
        // A successful call proves any earlier quota refusal has passed.
        if (healthy && _state.value.rateLimit != null) {
            _state.update { it.copy(rateLimit = null) }
        }
    }

    /** Publishes typed quota information and a bounded explanation for a refused request. */
    private fun noteRateLimit(result: ApiResult.Http) {
        if (!RateLimitParser.isRateLimited(result)) return
        val info = RateLimitParser.parse(result, clock())
        _state.update { it.copy(rateLimit = info, banner = info.message) }
    }

    private fun startStream() {
        socketJob?.cancel()
        socketJob = scope.launch {
            var backoffMs = 1_000L
            while (isActive) {
                val conv = conversation ?: ensureConversation(profile ?: return@launch)
                if (conv == null) {
                    delay(3_000)
                    continue
                }
                val sessionKey = conv.sessionApiKey
                val url = conv.conversationUrl?.let { SessionSocket.socketUrl(it, conv.id, lastSeq) }
                if (sessionKey == null || url == null) {
                    _state.update { it.copy(connection = Connection.OFFLINE) }
                    delay(3_000)
                    continue
                }
                _state.update { it.copy(connection = Connection.CONNECTING) }
                var connected = false
                var live = false
                val code = socket.run(url, sessionKey, onConnected = { connected = true }) { frame ->
                    if (!live) {
                        live = true
                        socketLive = true
                        _state.update { it.copy(connection = Connection.LIVE) }
                    }
                    enqueueInbound(Inbound(conv.id, frame))
                }
                socketLive = false
                // An established session proves the server is reachable even when it stayed
                // idle and delivered no frame: the next reconnect must not wait out the old
                // backoff.
                if (connected || live) backoffMs = 1_000L
                // Persist a cursor left pending by the last drained burst before sleeping.
                flushCursor()
                _state.update {
                    it.copy(connection = if (isAppForeground()) Connection.POLLING else Connection.OFFLINE)
                }
                if (code == 4001) {
                    if (expiredSession(profile)) return@launch
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
                    continue
                }
                if (code == 4004) {
                    conversation = null
                    when (ensureConversationStatus(profile ?: return@launch)) {
                        is EnsureResult.Ready -> Unit
                        EnsureResult.Gone -> {
                            _state.update { it.copy(banner = "Percakapan tidak ditemukan di server.") }
                            return@launch
                        }
                        // Offline is not a deleted conversation: keep retrying the stream.
                        EnsureResult.Offline -> Unit
                    }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    /** True while [conversationId] is the one on screen; guards every shared write. */
    private fun isCurrent(conversationId: String): Boolean = activeMeta?.id == conversationId

    private suspend fun processFrame(frame: JsonObject) {
        when (frame.str("type")) {
            "durable" -> {
                val seq = runCatching { frame["seq"]?.jsonPrimitive?.longOrNull }.getOrNull()
                if (seq != null && seq > lastSeq) lastSeq = seq
                val event = frame["event"] as? JsonObject ?: return
                val mapped = EventMapper.map(event)
                if (mapped is EventMapper.Mapped.Message && !mapped.mine) {
                    // The durable message is the end of the stream. Matching on the item id
                    // alone left the live bubble behind whenever the ids differed.
                    clearStreamingIfMatches(mapped.id, force = true)
                }
                val store = eventStore ?: return
                val convId = activeMeta?.id ?: return
                // Mark the cursor pending; the consumer flushes it once per drained burst.
                ingest(event, store, convId, notify = true).forEach { message ->
                    publish(message)
                    touchMeta(message)
                }
            }
            "item_started" -> {
                streamingItemId = frame.str("item_id")
                val text = synchronized(streaming) {
                    streaming.clear()
                    ""
                }
                _state.update { it.copy(streamingActive = true, streamingText = text) }
                updateAgentProgress(AgentRunPhase.WRITING, activity = "Menulis jawaban")
            }
            "delta" -> {
                if (frame.str("kind") == "text") {
                    val chunk = frame.str("content").orEmpty()
                    // activateState clears this buffer from another coroutine; the lock keeps
                    // the append from interleaving with it.
                    val text = synchronized(streaming) {
                        streaming.append(chunk)
                        streaming.toString()
                    }
                    _state.update { it.copy(streamingText = text) }
                    if (_state.value.agentProgress?.phase != AgentRunPhase.WRITING) {
                        updateAgentProgress(AgentRunPhase.WRITING, activity = "Menulis jawaban")
                    }
                }
            }
            "sync" -> {
                // The server does not replay the backlog: it only says "you are current
                // up to through_seq". Catch up over REST so correctness never depends on
                // the socket — but never inside the frame consumer, or a slow request
                // stalls every later frame.
                frame["through_seq"]?.jsonPrimitive?.longOrNull?.let { if (it > lastSeq) lastSeq = it }
                requestSync()
            }
            "item_aborted" -> clearStreamingIfMatches(frame.str("item_id"))
            "error" -> {
                val detail = frame.str("detail") ?: "Ada masalah pada aliran data."
                _state.update { it.copy(banner = detail) }
                updateAgentProgress(AgentRunPhase.FAILED, activity = "Gagal", failure = detail)
            }
            else -> Unit
        }
    }

    private fun clearStreamingIfMatches(itemId: String?, force: Boolean = false) {
        if (!force && itemId != null && streamingItemId != null && streamingItemId != itemId) return
        streamingItemId = null
        synchronized(streaming) { streaming.clear() }
        _state.update { it.copy(streamingActive = false, streamingText = "") }
    }

    /** Conflated REST catch-up: many "sync" frames collapse into one walk. */
    private fun requestSync() {
        syncRequests.incrementAndGet()
        syncRequested.set(true)
        if (syncRunner?.isActive == true) return
        syncRunner = scope.launch {
            while (syncRequested.getAndSet(false)) {
                val current = profile ?: return@launch
                val conv = conversation ?: continue
                runCatching { syncEvents(current, conv, notify = !isAppForeground()) }
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(if (isAppForeground()) 10_000 else 20_000)
                val snapshot = _state.value
                val current = profile ?: continue
                if (snapshot.phase != Phase.CHAT) continue
                if (!isAppForeground() && !snapshot.backgroundEnabled) continue
                val conv = conversation ?: continue
                if (isAppForeground() && !socketLive) {
                    _state.update { it.copy(connection = Connection.POLLING) }
                }
                // Sandbox/execution status only changes server-side. With the socket live the
                // Status events keep it current; without it the poll is the only source, so a
                // third-tick cadence would show a 30 s stale "berpikir…".
                ticks++
                if (!socketLive || ticks % 3 == 0) refreshConversation(current)
                syncEvents(current, conv, notify = !isAppForeground())
            }
        }
    }

    /**
     * The server echoes our own message as a MessageEvent. Keeping both the optimistic
     * bubble and the echo would show every message twice, so the newest unconfirmed
     * local bubble with the same text is dropped.
     */
    private fun fingerprint(message: ChatMessage): String = "${message.mine}|${message.timestampMs}|${message.text}"

    private fun rememberOutgoing(text: String) {
        val now = clock()
        synchronized(echoLock) {
            recentOutgoing.entries.removeAll { now - it.value > ECHO_WINDOW_MS }
            echoAccepted.remove(text)
            recentOutgoing[text] = now
        }
    }

    /**
     * The server can echo one sent message twice under different labels (user and agent) and
     * different timestamps. The first arrival wins and replaces the optimistic bubble; every
     * later copy inside the window is the same message and is dropped. The claim is atomic
     * because the socket and the REST catch-up can ingest the two copies at the same time.
     */
    private fun isDuplicateEcho(text: String): Boolean {
        val key = text.trim()
        val now = clock()
        return synchronized(echoLock) {
            val sentAt = recentOutgoing[key] ?: return false
            if (now - sentAt > ECHO_COPY_WINDOW_MS) return false
            !echoAccepted.add(key)
        }
    }

    private suspend fun dropLocalEcho(text: String) {
        val now = clock()
        val candidate = _state.value.messages
            .filter {
                EchoRules.isLocal(it) &&
                    it.state != SendState.FAILED &&
                    it.text.trim() == text.trim() &&
                    // Only a just-sent message can be echoed back; older identical text is a
                    // message the user really sent again.
                    now - it.timestampMs < ECHO_WINDOW_MS
            }
            .maxByOrNull { it.timestampMs } ?: return
        eventStore?.remove(candidate.id)
        _state.update { state -> state.copy(messages = state.messages.filterNot { it.id == candidate.id }) }
    }

    private fun advanceServerCursor(timestampMs: Long, persist: Boolean = true) {
        if (timestampMs <= lastServerTs) return
        lastServerTs = timestampMs
        val meta = activeMeta ?: return
        val updatedMeta = meta.copy(lastEventTs = timestampMs)
        activeMeta = updatedMeta
        if (!persist) {
            // A page of 60 events used to seal the whole profile 60 times; the page end
            // writes the final cursor once.
            cursorPersistPending = true
            return
        }
        persistMeta(updatedMeta)
    }

    private fun persistMeta(meta: ConversationMeta, row: Boolean = false) {
        cursorPersistPending = false
        updateProfile { current ->
            current.copy(
                conversations = sortConversations(
                    current.conversations.map { stored ->
                        if (stored.id != meta.id) {
                            stored
                        } else if (row) {
                            stored.mergeRow(
                                meta,
                            )
                        } else {
                            stored.copy(lastEventTs = maxOf(stored.lastEventTs, meta.lastEventTs))
                        }
                    },
                ),
            )
        }
    }

    /**
     * Field-wise merge: a cursor or preview write must never put back an older draft. Replacing
     * the whole row with a snapshot is what lost drafts before.
     */
    private fun ConversationMeta.mergeRow(fresh: ConversationMeta): ConversationMeta = copy(
        title = if (customTitle == null) fresh.title else title,
        preview = fresh.preview.ifBlank { preview },
        updatedAt = maxOf(updatedAt, fresh.updatedAt),
        lastEventTs = maxOf(lastEventTs, fresh.lastEventTs),
        lastActivity = fresh.lastActivity.ifBlank { lastActivity },
        lastActivityDetail = fresh.lastActivityDetail.ifBlank { lastActivityDetail },
        lastActivityAt = maxOf(lastActivityAt, fresh.lastActivityAt),
        // The count describes the latest run, so a new run may legitimately be smaller.
        activityCount = fresh.activityCount,
        executionStatus = fresh.executionStatus ?: executionStatus,
        sandboxStatus = fresh.sandboxStatus ?: sandboxStatus,
        lastReplyAt = maxOf(lastReplyAt, fresh.lastReplyAt),
        lastReadAt = maxOf(lastReadAt, fresh.lastReadAt),
        unread = fresh.unread,
        summaryFetchedAt = maxOf(summaryFetchedAt, fresh.summaryFetchedAt),
    )

    /** Flushes a cursor left pending by batching, e.g. when a walk was interrupted. */
    private fun flushCursor() {
        if (!cursorPersistPending) return
        val meta = activeMeta ?: return
        persistMeta(meta)
    }

    private fun JsonObject.str(key: String): String? = runCatching {
        (this[key] as? JsonPrimitive)?.contentOrNull
    }.getOrNull()

    private companion object {
        const val DEFAULT_TITLE = "Percakapan baru"

        /** How long an optimistic bubble can still be the echo of an incoming message. */
        const val ECHO_WINDOW_MS = 10 * 60 * 1000L

        /** How long a second copy of an already accepted echo is still the same message. */
        const val ECHO_COPY_WINDOW_MS = 2 * 60 * 1000L

        /** 100 events per page; 20 pages keeps a long conversation complete but bounded. */
        const val MAX_HISTORY_PAGES = 20

        /** 100 conversations per page; 20 pages is far beyond any realistic account. */
        const val MAX_CONVERSATION_PAGES = 20

        /** Typing is saved after a pause, not on every keystroke. */
        const val DRAFT_SAVE_MS = 500L
        const val INCREMENTAL_PAGES = 5

        /** Messages shown per load; older ones stay on disk until asked for. */
        const val HISTORY_PAGE_SIZE = 1_500

        /** Debounce for list-row (title/preview/cursor) writes. */
        const val META_SAVE_MS = 1_200L

        /** Agent Pulse: one list request every 30 s while the list is visible. */
        const val PULSE_INTERVAL_MS = 30_000L
        const val PULSE_BACKGROUND_MS = 5 * 60_000L

        /** Per pulse, fetch at most this many changed rows and this many messages each. */
        const val PULSE_FETCH_LIMIT = 12
        const val PULSE_MESSAGE_LIMIT = 5
        const val PULSE_PREVIEW_MAX = 120
        const val SUMMARY_RETRY_BASE_MS = 60_000L
        const val SUMMARY_RETRY_MAX_MS = 30 * 60_000L
        const val SUMMARY_LOCAL_RETRY_MS = 10 * 60_000L
        const val SUMMARY_RETRY_MAX_SHIFT = 5
        const val PULSE_RETRY_MS = 100L

        /** Bounded socket buffer: a burst overflows and falls back to REST instead of growing. */
        const val INBOUND_CAPACITY = 256

        /** Outbox retries grow to a minute and then stay there instead of spinning. */
        const val MAX_OUTBOX_BACKOFF_MS = 60_000L
        const val INITIAL_OUTBOX_BACKOFF_MS = 1_000L
        const val MAX_BACKOFF_SHIFT = 6

        /** One line of agent reasoning is enough for the activity line. */
        const val AGENT_ACTIVITY_MAX = 80

        const val UPLOAD_CANCELLED_REASON = "Unggahan dibatalkan."
    }
}
