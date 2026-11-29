package dev.rollink.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.rollink.chat.data.ApiClient
import dev.rollink.chat.data.AppConversation
import dev.rollink.chat.data.ConversationRepository
import dev.rollink.chat.data.EventStore
import dev.rollink.chat.data.OutboxEntry
import dev.rollink.chat.data.OutboxStore
import dev.rollink.chat.data.SecretBox
import dev.rollink.chat.data.SessionSocket
import dev.rollink.chat.data.TokenStore
import dev.rollink.chat.domain.AgentRunPhase
import dev.rollink.chat.domain.Connection
import dev.rollink.chat.domain.ConversationMeta
import dev.rollink.chat.domain.MessageKind
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.RateLimitKind
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.domain.SendState
import java.time.Instant
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class MemorySecretBox : SecretBox {
    override fun seal(plain: String): String = "sealed:$plain"
    override fun open(sealed: String): String? = sealed.removePrefix("sealed:").takeIf { sealed.startsWith("sealed:") }
}

/**
 * Fake OpenHands API. Conversations are numbered c-1, c-2, ... so a test can prove that
 * each one keeps its own event stream while sharing sandbox s-1.
 */
private class FakeAgentApi(private val baseUrl: String) : Dispatcher() {
    @Volatile
    var resumed = false

    /** Mirrors the server: a 409 means the sandbox needs a resume before the retry. */
    @Volatile
    var paused = false

    /** Holds the resume call open so a test can switch conversations mid-flight. */
    @Volatile
    var resumeDelayMs: Long = 0

    /** The /users/me probe answers 401, so a 401 really is a dead session. */
    @Volatile
    var meUnauthorized = false

    /** Start tasks answer WORKING until this is true, like a slow sandbox setup. */
    @Volatile
    var startTasksReady = true

    /** Conversations the account already owns, as the search endpoint would return them. */
    @Volatile
    var serverConversations: List<String> = emptyList()

    /** Per-conversation `updated_at`, so a test can model a server-side change. */
    @Volatile
    var updatedAtByConversation: Map<String, String> = emptyMap()

    /** Repo connected to each conversation, as `/app-conversations/search` reports it. */
    @Volatile
    var repositoryByConversation: Map<String, String?> = emptyMap()

    /** Conversations whose summary endpoint must fail, to exercise retry backoff. */
    @Volatile
    var eventFailureIds: Set<String> = emptySet()

    /** Older history the fake serves page by page. */
    @Volatile
    var historyTexts: List<String> = emptyList()

    /** Per-conversation history; falls back to [historyTexts]. */
    @Volatile
    var historyByConversation: Map<String, List<String>> = emptyMap()

    /** Makes one conversation's events endpoint slow, to exercise switch races. */
    @Volatile
    var eventsDelayMs: Map<String, Long> = emptyMap()

    /** Makes the conversation list slow, to exercise refresh-versus-switch races. */
    @Volatile
    var listDelayMs: Long = 0

    @Volatile
    var pageSize: Int = 100

    /** Simulates the socket and the REST catch-up delivering the same message twice. */
    var duplicateEvents: Boolean = false

    /** Reasoning-only events, the way the server emits the agent's "Thinking" text. */
    @Volatile
    var thinkingTexts: List<String> = emptyList()

    /** Tool actions, the way the server emits ActionEvent summaries. */
    @Volatile
    var activityTexts: List<String> = emptyList()

    /** One assistant event that carries both the answer and its reasoning. */
    @Volatile
    var answerWithReasoning: Pair<String, String>? = null

    /** Raw task_list JSON for a task_tracker ActionEvent. */
    @Volatile
    var taskListJson: String? = null

    /** Verbatim event payloads, used to replay the exact shapes production sends. */
    @Volatile
    var extraEvents: List<String> = emptyList()

    /** Verbatim events stamped after the fake's default status, for ordering tests. */
    @Volatile
    var lateEvents: List<String> = emptyList()

    /** Request log, so tests can assert ordering instead of guessing at timings. */
    val requestLog: MutableList<String> = CopyOnWriteArrayList()
    val sendBodies: MutableList<String> = CopyOnWriteArrayList()

    @Volatile
    var memoryEnabled: Boolean = true

    @Volatile
    var memoryText: String = "pengguna menyukai jawaban ringkas"

    @Volatile
    var settingsPostFails: Boolean = false

    /** Simulates a slow network so optimistic UI can be observed. */
    @Volatile
    var settingsDelayMs: Long = 0

    val settingsBodies: MutableList<String> = CopyOnWriteArrayList()

    private val sendFailures = ArrayDeque<Int>()

    /** When true the server accepts the message but never echoes it back as an event. */
    @Volatile
    var suppressSendEcho: Boolean = false

    /** Holds the send response so the optimistic composer state can be observed. */
    @Volatile
    var sendDelayMs: Long = 0

    /** Makes the workspace lookup slow, so upload cancellation can be triggered mid-send. */
    @Volatile
    var workspaceDelayMs: Long = 0

    /** Holds the upload response, so upload progress can be observed. */
    @Volatile
    var uploadDelayMs: Long = 0

    /** Answers the upload with 500, to pair with a cancel request. */
    @Volatile
    var uploadFails: Boolean = false

    /** When true DELETE /app-conversations/{id} answers 500. */
    @Volatile
    var deleteFails: Boolean = false

    /** Per-conversation DELETE failures, so a batch can fail partially. */
    @Volatile
    var deleteFailIds: Set<String> = emptySet()

    /** Answers 401 on the events endpoint once: a hiccup, not an expired session. */
    @Volatile
    var unauthorizedOnceOnEvents: Boolean = false
    private val startIds = AtomicInteger(0)

    // Read while MockWebServer appends from its dispatcher thread; CopyOnWrite makes
    // iteration (filter/count/toString in assertions) safe without external locking.
    val calls: MutableList<String> = CopyOnWriteArrayList()
    val startBodies: MutableList<String> = CopyOnWriteArrayList()
    val sent: MutableMap<String, MutableList<String>> = Collections.synchronizedMap(mutableMapOf())

    /** Conversation id -> socket session key; only listed conversations open a socket. */
    @Volatile
    var socketKeys: Map<String, String> = emptyMap()

    /** Drives the fake socket: the test sends frames or closes it from here. */
    @Volatile
    var onSocket: ((WebSocket, String) -> Unit)? = null

    /** WebSocket upgrades accepted, so a test can measure the reconnect cadence. */
    val socketConnects = AtomicInteger(0)

    private fun isoSecond(epochSecond: Long): String =
        java.time.LocalDateTime.ofEpochSecond(epochSecond, 0, java.time.ZoneOffset.UTC).toString() + "Z"

    /** Adds an event that the next sync will see as brand new. */
    fun addServerMessage(conversationId: String, text: String) {
        sent.getOrPut(conversationId) { CopyOnWriteArrayList() }.add(text)
    }

    /** Echoes a just-sent message back with the agent label the real server sometimes uses. */
    var echoAsAgent: Boolean = false

    fun addAgentEcho(conversationId: String, text: String) {
        val updated = historyByConversation.toMutableMap()
        val list = (updated[conversationId] ?: historyTexts).toMutableList()
        list += text
        updated[conversationId] = list
        historyByConversation = updated
    }

    fun failNextSend(code: Int) {
        synchronized(sendFailures) { sendFailures.addLast(code) }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "NestedBlockDepth")
    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty()
        calls.add("${request.method} $path")
        return when {
            path.startsWith("/api/v1/users/me") ->
                if (meUnauthorized) {
                    MockResponse().setResponseCode(401).setBody("""{"detail":"nope"}""")
                } else {
                    json("""{"id":"u-1","email":"p@example.com"}""")
                }

            request.method == "POST" && path == "/api/v1/app-conversations" -> {
                startBodies.add(request.body.readUtf8())
                val n = startIds.incrementAndGet()
                json("""{"id":"task-$n","status":"WORKING"}""")
            }

            path.startsWith("/api/v1/app-conversations/start-tasks") -> {
                val taskId = path.substringAfter("ids=")
                val n = taskId.removePrefix("task-").toIntOrNull() ?: 1
                if (!startTasksReady) return json("""[{"id":"$taskId","status":"WORKING"}]""")
                json(
                    """[{"id":"$taskId","status":"READY","sandbox_id":"s-1",""" +
                        """"app_conversation_id":"c-$n"}]""",
                )
            }

            path == "/api/v1/settings" && request.method == "GET" -> json(
                """{"enable_memory_context":$memoryEnabled,"memory_context":"$memoryText"}""",
            )

            path == "/api/v1/settings" && request.method == "POST" -> {
                if (settingsDelayMs > 0) Thread.sleep(settingsDelayMs)
                val body = request.body.readUtf8()
                settingsBodies.add(body)
                if (settingsPostFails) {
                    MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}""")
                } else {
                    memoryEnabled = body.contains("\"enable_memory_context\":true")
                    json("""{"message":"Settings stored"}""")
                }
            }

            request.method == "GET" && path.startsWith("/api/v1/app-conversations/search") -> {
                requestLog += "list"
                if (listDelayMs > 0) Thread.sleep(listDelayMs)
                val page = request.requestUrl?.queryParameter("page_id")?.toIntOrNull() ?: 0
                val start = page * pageSize
                val slice = serverConversations.drop(start).take(pageSize)
                val items = slice.map { id ->
                    val updatedAt = updatedAtByConversation[id] ?: "2026-11-24T00:00:00Z"
                    val repo = repositoryByConversation[id]
                    val repoJson = if (repo.isNullOrBlank()) {
                        """"selected_repository":null,"selected_branch":null,""" +
                            """"git_provider":null,"repositories":[]"""
                    } else {
                        """"selected_repository":"$repo","selected_branch":"main",""" +
                            """"git_provider":"github","repositories":[{"repository":"$repo",""" +
                            """"branch":"main","git_provider":"github","status":"cloned",""" +
                            """"primary":true}]"""
                    }
                    """{"id":"$id","sandbox_id":"s-$id","sandbox_status":"RUNNING",""" +
                        """"execution_status":"idle","title":"Judul $id",""" +
                        """"created_at":"2026-11-24T00:00:00Z",""" +
                        """"updated_at":"$updatedAt",$repoJson}"""
                }
                val next = if (start + pageSize < serverConversations.size) page + 1 else null
                json("""{"items":[${items.joinToString(",")}],"next_page_id":${next?.toString() ?: "null"}}""")
            }

            request.method == "GET" && path.startsWith("/api/v1/app-conversations?ids=") -> {
                val id = path.substringAfter("ids=")
                json(conversationJson(id))
            }

            request.method == "DELETE" && path.startsWith("/api/v1/app-conversations/") -> {
                val id = path.substringAfterLast('/')
                if (deleteFails || id in deleteFailIds) {
                    MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}""")
                } else {
                    json("""{"success":true}""")
                }
            }

            request.method == "POST" && path.startsWith("/api/v1/sandboxes/") -> {
                if (resumeDelayMs > 0) Thread.sleep(resumeDelayMs)
                resumed = true
                paused = false
                json("{}")
            }

            path.contains("/send-message") -> {
                val conversationId = path.substringAfter("/api/v1/app-conversations/")
                    .substringBefore("/send-message")
                if (sendDelayMs > 0) Thread.sleep(sendDelayMs)
                val code = synchronized(sendFailures) { sendFailures.removeFirstOrNull() } ?: 200
                if (code == 200) {
                    val rawBody = request.body.readUtf8()
                    sendBodies += rawBody
                    runCatching {
                        Json.parseToJsonElement(rawBody)
                            .jsonObject["content"]!!.jsonArray[0]
                            .jsonObject["text"]!!.jsonPrimitive.contentOrNull
                    }.getOrNull()?.let { text ->
                        if (!suppressSendEcho) {
                            sent.getOrPut(conversationId) { CopyOnWriteArrayList() }
                                .add(text)
                        }
                        if (echoAsAgent) addAgentEcho(conversationId, text)
                    }
                    json("""{"success":true,"sandbox_status":"RUNNING"}""")
                } else {
                    if (code == 409) paused = true
                    MockResponse().setResponseCode(code).setBody("""{"detail":"failure $code"}""")
                }
            }

            path.contains("/events/search") -> {
                if (unauthorizedOnceOnEvents) {
                    unauthorizedOnceOnEvents = false
                    return MockResponse().setResponseCode(401).setBody("""{"detail":"nope"}""")
                }
                val conversationId = path.substringAfter("/api/v1/conversation/").substringBefore("/events/search")
                if (conversationId in eventFailureIds) {
                    return MockResponse().setResponseCode(500).setBody("""{"detail":"summary down"}""")
                }
                val pageId = path.substringAfter("page_id=", "").substringBefore("&").ifBlank { null }
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                val incremental = path.contains("timestamp__gte=")
                requestLog += "events:$conversationId"
                eventsDelayMs[conversationId]?.let { Thread.sleep(it) }
                json(eventsJson(conversationId, pageId, incremental))
            }

            path.contains("/api/conversations/") && request.method == "GET" -> {
                if (workspaceDelayMs > 0) Thread.sleep(workspaceDelayMs)
                json("""{"workspace":{"working_dir":"/workspace/project"}}""")
            }

            path.contains("/api/file/upload") -> {
                if (uploadDelayMs > 0) Thread.sleep(uploadDelayMs)
                if (uploadFails) {
                    MockResponse().setResponseCode(500).setBody("""{"detail":"upload gagal"}""")
                } else {
                    json("""{"success":true}""")
                }
            }

            path.startsWith("/sockets/session/") -> {
                socketConnects.incrementAndGet()
                MockResponse().withWebSocketUpgrade(
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            onSocket?.invoke(webSocket, path)
                        }
                    },
                )
            }

            else -> MockResponse().setResponseCode(404).setBody("{}")
        }
    }

    /**
     * Events ordered oldest first, then served the way the API does: newest page first when
     * there is no cursor, oldest first when a cursor is supplied.
     */
    private fun eventsJson(conversationId: String, pageId: String?, incremental: Boolean): String {
        data class Ev(val id: String, val ts: String, val json: String)

        val events = mutableListOf<Ev>()
        (historyByConversation[conversationId] ?: historyTexts).forEachIndexed { index, text ->
            val ts = isoSecond(HISTORY_BASE + index)
            val eventId = "hist-$conversationId-$index"
            val body = """{"id":"$eventId","kind":"MessageEvent","source":"agent",""" +
                """"timestamp":"$ts",""" +
                """"llm_message":{"role":"assistant","content":[{"type":"text","text":"$text"}]}}"""
            events += Ev(id = eventId, ts = ts, json = body)
            if (duplicateEvents) {
                events += Ev(
                    id = "$eventId-copy",
                    ts = ts,
                    json = body.replace("\"id\":\"$eventId\"", "\"id\":\"$eventId-copy\""),
                )
            }
        }
        thinkingTexts.forEachIndexed { index, text ->
            val ts = isoSecond(HISTORY_BASE + 5000 + index)
            val eventId = "think-$conversationId-$index"
            events += Ev(
                id = eventId,
                ts = ts,
                json = """{"id":"$eventId","kind":"MessageEvent","source":"agent",""" +
                    """"timestamp":"$ts","llm_message":{"role":"assistant","content":[],""" +
                    """"reasoning_content":"$text"}}""",
            )
        }
        activityTexts.forEachIndexed { index, text ->
            val ts = isoSecond(HISTORY_BASE + 6000 + index)
            val eventId = "act-$conversationId-$index"
            events += Ev(
                id = eventId,
                ts = ts,
                json = """{"id":"$eventId","kind":"ActionEvent","source":"agent",""" +
                    """"timestamp":"$ts","summary":"$text","tool_name":"terminal",""" +
                    """"action":{"command":"echo $text"}}""",
            )
        }
        answerWithReasoning?.let { (answer, reasoning) ->
            val ts = isoSecond(HISTORY_BASE + 7000)
            val eventId = "combo-$conversationId"
            events += Ev(
                id = eventId,
                ts = ts,
                json = """{"id":"$eventId","kind":"MessageEvent","source":"agent",""" +
                    """"timestamp":"$ts","llm_message":{"role":"assistant",""" +
                    """"content":[{"type":"text","text":"$answer"}],""" +
                    """"reasoning_content":"$reasoning"}}""",
            )
        }
        taskListJson?.let { list ->
            val ts = isoSecond(HISTORY_BASE + 8000)
            val eventId = "tasks-$conversationId"
            events += Ev(
                id = eventId,
                ts = ts,
                json = """{"id":"$eventId","kind":"ActionEvent","source":"agent",""" +
                    """"timestamp":"$ts","tool_name":"task_tracker",""" +
                    """"action":{"command":"plan","task_list":$list}}""",
            )
        }
        extraEvents.forEachIndexed { index, raw ->
            val ts = isoSecond(HISTORY_BASE + 9000 + index)
            events += Ev(id = "extra-$conversationId-$index", ts = ts, json = raw)
        }
        lateEvents.forEachIndexed { index, raw ->
            val ts = "2026-11-25T00:02:${(index + 1).toString().padStart(2, '0')}"
            events += Ev(id = "late-$conversationId-$index", ts = ts, json = raw)
        }
        val snapshot = sent[conversationId]?.toList().orEmpty()
        snapshot.forEachIndexed { index, text ->
            events += Ev(
                id = "srv-$conversationId-user-${index + 1}",
                ts = "2026-11-25T00:01:${(index + 1).toString().padStart(2, '0')}",
                json = """{"id":"srv-$conversationId-user-${index + 1}","kind":"MessageEvent",""" +
                    """"source":"user","timestamp":"2026-11-25T00:01:${(index + 1).toString().padStart(2, '0')}",""" +
                    """"llm_message":{"role":"user","content":[{"type":"text","text":"$text"}]}}""",
            )
        }
        events += Ev(
            id = "srv-$conversationId-status",
            ts = "2026-11-25T00:00:01",
            json = """{"id":"srv-$conversationId-status","kind":"ConversationStateUpdateEvent",""" +
                """"source":"environment","timestamp":"2026-11-25T00:00:01","key":"execution_status",""" +
                """"value":"finished"}""",
        )
        events += Ev(
            id = "srv-$conversationId-agent",
            ts = "2026-11-25T00:00:02",
            json = """{"id":"srv-$conversationId-agent","kind":"MessageEvent","source":"agent",""" +
                """"timestamp":"2026-11-25T00:00:02","llm_message":{"role":"assistant",""" +
                """"content":[{"type":"text","text":"balasan $conversationId"}]}}""",
        )
        val ordered = events.sortedBy { it.ts }

        val page: List<Ev>
        val nextPage: String?
        if (incremental) {
            page = ordered
            nextPage = null
        } else {
            val endExclusive = pageId?.removePrefix("at:")?.toIntOrNull() ?: ordered.size
            val start = maxOf(0, endExclusive - pageSize)
            page = ordered.subList(start, endExclusive).asReversed()
            nextPage = if (start > 0) "at:$start" else null
        }
        return buildJsonObject {
            put("items", buildJsonArray { page.forEach { add(Json.parseToJsonElement(it.json)) } })
            put("next_page_id", nextPage?.let { JsonPrimitive(it) } ?: JsonNull)
        }.toString()
    }

    private companion object {
        const val HISTORY_BASE = 1_700_000_000L
    }

    private fun conversationJson(id: String): String {
        val key = socketKeys[id]?.let { "\"$it\"" } ?: "null"
        return """[{"id":"$id","sandbox_id":"s-1","sandbox_status":"${if (paused) "PAUSED" else "RUNNING"}",""" +
            """"execution_status":"finished","conversation_url":"$baseUrl/api/conversations/$id",""" +
            """"session_api_key":$key}]"""
    }

    private fun json(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .addHeader("Content-Type", "application/json")
        .setBody(body)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConversationRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var api: FakeAgentApi
    private lateinit var tokens: TokenStore
    private lateinit var repo: ConversationRepository
    private lateinit var context: Context

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = FakeAgentApi(baseUrl = server.url("/").toString())
        server.dispatcher = api

        context = ApplicationProvider.getApplicationContext<Context>()
        val client = ApiClient(baseUrl = server.url("/").toString())
        tokens = TokenStore(context, MemorySecretBox())
        repo = ConversationRepository(
            context = context,
            api = client,
            tokens = tokens,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        repo.start()
        val listCallsBefore = api.calls.count { it.contains("/app-conversations/search") }
        repo.login("token-123")
        await("signed in") { repo.state.value.phase == Phase.CHAT }
        await("login list settled", timeoutMs = 20_000) {
            api.calls.count { it.contains("/app-conversations/search") } > listCallsBefore &&
                !repo.state.value.listRefreshing
        }
        repo.newConversation()
        await("conversation ready") {
            repo.state.value.sandboxStatus == "RUNNING" && !repo.state.value.creating
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `agent reasoning is stored as thinking and never announced as a reply`() {
        api.thinkingTexts = listOf("Saya periksa berkas dulu")
        val replies = mutableListOf<String>()
        val watcher = CoroutineScope(Dispatchers.Default).launch {
            repo.agentReplies.collect { replies += it.text }
        }
        runBlocking { repo.syncNow() }
        await("reasoning stored") {
            repo.state.value.messages.any { it.kind == MessageKind.THINKING }
        }
        val thinking = repo.state.value.messages.first { it.kind == MessageKind.THINKING }
        assertEquals("Saya periksa berkas dulu", thinking.text)
        assertTrue(
            "reasoning must not be announced as an agent reply",
            replies.none { it.contains("periksa berkas") },
        )
        watcher.cancel()
    }

    @Test
    fun `an event with an answer and reasoning shows both rows`() {
        api.answerWithReasoning = "Selesai." to "sudah selesai"
        runBlocking { repo.syncNow() }

        await("both rows stored") {
            val messages = repo.state.value.messages
            messages.any { it.kind == MessageKind.THINKING && it.text == "sudah selesai" } &&
                messages.any { it.kind == MessageKind.TEXT && it.text == "Selesai." }
        }
    }

    @Test
    fun `task tracker events become a task card`() {
        api.taskListJson = """[{"title":"Riset","status":"done"},""" +
            """{"title":"Rilis","status":"todo"}]"""
        runBlocking { repo.syncNow() }

        await("task card stored") {
            repo.state.value.messages.any {
                it.kind == MessageKind.TASKS && it.tasks.map { task -> task.title } == listOf("Riset", "Rilis")
            }
        }
    }

    @Test
    fun `a list refresh walks every server page`() {
        api.serverConversations = listOf("c-1", "c-2", "c-3", "c-4", "c-5")
        api.pageSize = 2

        repo.showList()

        await("last page merged") {
            repo.state.value.conversations.map { it.id }.containsAll(listOf("c-1", "c-2", "c-3", "c-4", "c-5"))
        }
    }

    @Test
    fun `a conversation records its GitHub repository from the server list`() {
        api.serverConversations = listOf("c-1")
        api.repositoryByConversation = mapOf("c-1" to "rollinkxx/Openhands-AI")
        repo.showList()

        await("repo mapped") {
            repo.state.value.conversations.firstOrNull { it.id == "c-1" }?.repoFullName != null
        }
        val meta = repo.state.value.conversations.first { it.id == "c-1" }
        assertEquals("github", meta.repoProvider)
        assertEquals("rollinkxx/Openhands-AI", meta.repoFullName)
        assertEquals("main", meta.repoBranch)
        assertEquals("cloned", meta.repoStatus)
        assertTrue(meta.hasRepository)
    }

    @Test
    fun `a conversation without a repository has no repo data`() {
        api.serverConversations = listOf("c-1")
        repo.showList()
        await("c-1 listed") { repo.state.value.conversations.any { it.id == "c-1" } }

        val meta = repo.state.value.conversations.first { it.id == "c-1" }
        assertNull(meta.repoFullName)
        assertFalse(meta.hasRepository)
    }

    @Test
    fun `clearing the repository on the server clears the local badge`() {
        api.serverConversations = listOf("c-1")
        api.repositoryByConversation = mapOf("c-1" to "rollinkxx/Openhands-AI")
        repo.showList()
        await("repo mapped") {
            !repo.state.value.conversations.first { it.id == "c-1" }.repoFullName.isNullOrBlank()
        }

        api.repositoryByConversation = emptyMap()
        repo.showList()
        await("repo cleared") {
            repo.state.value.conversations.first { it.id == "c-1" }.repoFullName == null
        }
        assertFalse(repo.state.value.conversations.first { it.id == "c-1" }.hasRepository)
    }

    @Test
    fun `duplicate server ids become one conversation row`() {
        api.serverConversations = listOf("c-1", "c-1")
        repo.showList()
        await("c-1 listed") { repo.state.value.conversations.any { it.id == "c-1" } }

        assertEquals(1, repo.state.value.conversations.count { it.id == "c-1" })
    }

    @Test
    fun `a suspicious empty server list keeps local conversations`() {
        api.serverConversations = listOf("c-1")
        repo.showList()
        await("c-1 listed") { repo.state.value.conversations.any { it.id == "c-1" } }
        await("server row observed") { repo.serverSeenCountForTest() > 0 }
        await("initial sync settled") { !repo.state.value.listRefreshing }

        api.serverConversations = emptyList()
        repo.showList()
        await("guard reported") { repo.state.value.listSyncError != null }

        assertTrue(repo.state.value.conversations.any { it.id == "c-1" })
    }

    @Test
    fun `a failed summary is backed off before it is retried`() {
        api.serverConversations = listOf("c-1")
        api.eventFailureIds = setOf("c-1")
        repo.showList()
        await("summary failure recorded") {
            repo.state.value.conversations.firstOrNull { it.id == "c-1" }?.summaryFailures == 1
        }

        val failed = repo.state.value.conversations.first { it.id == "c-1" }
        assertTrue("failure must schedule a retry later", failed.nextSummaryAttemptAt > System.currentTimeMillis())
        val attempts = api.requestLog.count { it == "events:c-1" }
        repo.showList()
        Thread.sleep(250)
        assertEquals(attempts, api.requestLog.count { it == "events:c-1" })
    }

    @Test
    fun `logout leaves no profile on disk and a new login starts from cursor zero`() {
        api.serverConversations = listOf("a-1")
        api.updatedAtByConversation = mapOf("a-1" to "2030-01-01T00:00:00Z")
        repo.showList()
        await("old cursor observed") { repo.pulseCursorForTest() > 0 }

        repo.logout()
        assertNull(tokens.load())
        assertEquals(0L, repo.pulseCursorForTest())

        api.serverConversations = listOf("b-1")
        api.updatedAtByConversation = mapOf("b-1" to "2026-11-24T00:00:00Z")
        repo.login("token-456")
        await("new account listed") { repo.state.value.conversations.any { it.id == "b-1" } }
        assertTrue(
            "new session must not inherit the old cursor",
            repo.pulseCursorForTest() < Instant.parse("2030-01-01T00:00:00Z").toEpochMilli(),
        )
    }

    @Test
    fun `six newer own messages do not replace the agent preview or raise unread`() {
        api.historyByConversation = mapOf("c-1" to listOf("balasan c-1"))
        api.serverConversations = listOf("c-1")
        api.updatedAtByConversation = mapOf("c-1" to "2026-11-24T00:00:00Z")
        repo.showList()
        await("agent preview") {
            repo.state.value.conversations.firstOrNull { it.id == "c-1" }?.preview == "balasan c-1"
        }
        val before = repo.state.value.conversations.first { it.id == "c-1" }.summaryFetchedAt

        api.sent["c-1"] = (1..6).map { "pesan saya $it" }.toMutableList()
        api.updatedAtByConversation = mapOf("c-1" to "2026-11-24T00:01:00Z")
        repo.showList()
        await("summary refreshed") {
            repo.state.value.conversations.first { it.id == "c-1" }.summaryFetchedAt > before
        }

        val meta = repo.state.value.conversations.first { it.id == "c-1" }
        assertEquals("balasan c-1", meta.preview)
        assertFalse("own messages must not mark unread: $meta", meta.unread)
    }

    @Test
    fun `opening a conversation keeps it read after returning to the list`() {
        api.serverConversations = listOf("c-1", "c-2")
        api.updatedAtByConversation = mapOf(
            "c-1" to "2026-11-24T00:00:00Z",
            "c-2" to "2026-11-24T00:00:01Z",
        )
        repo.showList()
        await("both rows listed", timeoutMs = 20_000) { repo.state.value.conversations.size == 2 }
        await("initial summaries settled", timeoutMs = 20_000) {
            repo.state.value.conversations.all { it.summaryFetchedAt > 0 }
        }

        val future = Instant.ofEpochMilli(System.currentTimeMillis() + 60_000).toString()
        api.lateEvents = listOf(
            """{"id":"late-c-2","kind":"MessageEvent","source":"agent",""" +
                """"timestamp":"$future","llm_message":{"role":"assistant",""" +
                """"content":[{"type":"text","text":"laporan siap"}]}}""",
        )
        api.updatedAtByConversation = mapOf("c-2" to future)
        repo.showList()
        await("c-2 unread", timeoutMs = 20_000) {
            repo.state.value.conversations.first { it.id == "c-2" }.unread
        }

        repo.openConversation("c-2")
        await("c-2 opened", timeoutMs = 20_000) { repo.state.value.activeConversationId == "c-2" }
        repo.showList()
        await("list visible", timeoutMs = 20_000) { repo.state.value.screen == Screen.LIST }

        val meta = repo.state.value.conversations.first { it.id == "c-2" }
        assertFalse("read row must stay read: $meta", meta.unread)
        val saved = tokens.load()!!.conversations.first { it.id == "c-2" }
        assertFalse("read state must be persisted: $saved", saved.unread)
    }

    @Test
    fun `pulse summary fills the row and marks a new agent reply unread`() {
        api.serverConversations = listOf("c-1", "c-2")
        api.updatedAtByConversation = mapOf(
            "c-1" to "2026-11-24T00:00:00Z",
            "c-2" to "2026-11-24T00:00:01Z",
        )
        val listCallsBefore = api.calls.count { it.contains("/app-conversations/search") }
        repo.showList()
        await("second conversation listed", timeoutMs = 20_000) {
            repo.state.value.conversations.any { it.id == "c-2" }
        }
        await("initial list started", timeoutMs = 20_000) {
            api.calls.count { it.contains("/app-conversations/search") } > listCallsBefore
        }
        await("initial list settled", timeoutMs = 20_000) { !repo.state.value.listRefreshing }
        await("initial summaries settled", timeoutMs = 20_000) {
            repo.state.value.conversations.all { it.summaryFetchedAt > 0 }
        }

        // Read c-2 once, then leave it: a later reply must be unread.
        repo.openConversation("c-2")
        await("c-2 open", timeoutMs = 20_000) {
            repo.state.value.screen == Screen.CHAT &&
                repo.state.value.conversationId == "c-2" &&
                !repo.state.value.loadingHistory
        }
        repo.openConversation("c-1")
        await("c-1 open", timeoutMs = 20_000) {
            repo.state.value.conversationId == "c-1" && !repo.state.value.loadingHistory
        }
        repo.showList()
        await("list visible", timeoutMs = 20_000) { repo.state.value.screen == Screen.LIST }
        await("list settled", timeoutMs = 20_000) { !repo.state.value.listRefreshing }

        val future = java.time.Instant.ofEpochMilli(System.currentTimeMillis() + 60_000).toString()
        api.lateEvents = listOf(
            """{"id":"late-agent","kind":"MessageEvent","source":"agent",""" +
                """"timestamp":"$future","llm_message":{"role":"assistant",""" +
                """"content":[{"type":"text","text":"laporan siap"}]}}""",
        )
        api.updatedAtByConversation = mapOf("c-2" to future)
        repo.showList()

        await("summary unread", timeoutMs = 20_000) {
            repo.state.value.conversations.any {
                it.id == "c-2" && it.preview == "laporan siap" && it.unread
            }
        }
        val meta = repo.state.value.conversations.first { it.id == "c-2" }
        assertTrue(
            "new reply must be unread: unread=${meta.unread} lastRead=${meta.lastReadAt} " +
                "lastReply=${meta.lastReplyAt} preview=${meta.preview}",
            meta.unread,
        )
        assertTrue("reply timestamp must be recorded", meta.lastReplyAt > 0)
    }

    @Test
    fun `blank previews are filled for every row`() {
        api.serverConversations = (1..13).map { "c-$it" }
        repo.showList()
        await("first page of previews") {
            repo.state.value.conversations.count { it.preview.isNotBlank() } >= 12
        }

        repo.showList()
        await("the queued row gets its preview") {
            repo.state.value.conversations.first { it.id == "c-13" }.preview == "balasan c-13"
        }
    }

    @Test
    fun `a complete server list removes rows deleted on the web`() {
        val stale = ConversationMeta(id = "deleted-on-web", updatedAt = 1, serverSeen = true)
        val merged = repo.mergeServerConversations(
            local = listOf(stale),
            server = listOf(AppConversation(id = "c-1")),
            pruneMissing = true,
        )

        assertTrue("deleted row survived: ${merged.map { it.id }}", merged.none { it.id == stale.id })
    }

    @Test
    fun `an active conversation deleted on the web leaves the transcript`() {
        // First the server shows c-1, so the device knows the server owns it.
        api.serverConversations = listOf("c-1")
        repo.showList()
        await("c-1 seen on the server") {
            repo.state.value.conversations.any { it.id == "c-1" && it.serverSeen }
        }

        // Then it disappears from the web and from every server page.
        api.serverConversations = listOf("c-2")
        repo.showList()

        await("active conversation replaced") {
            repo.state.value.activeConversationId == "c-2" && repo.state.value.conversationId == null
        }
        assertTrue(
            "the deletion must be explained: ${repo.state.value.banner}",
            repo.state.value.banner?.contains("dihapus") == true,
        )
    }

    @Test
    fun `a delayed list response cannot resurrect a logged-out account`() {
        api.serverConversations = listOf("c-1")
        api.listDelayMs = 600
        repo.showList()
        Thread.sleep(100)
        repo.logout()
        Thread.sleep(1_000)

        assertEquals(Phase.AUTH, repo.state.value.phase)
        assertTrue(repo.state.value.conversations.isEmpty())
        assertNull(tokens.load())
    }

    @Test
    fun `foreground wakes the pulse without waiting for the interval`() {
        api.serverConversations = listOf("c-1")
        repo.showList()
        await("pulse synced once", timeoutMs = 20_000) { repo.pulseSyncCountForTest() > 0 }
        val before = repo.pulseSyncCountForTest()

        repo.onForeground()
        await("foreground woke the pulse", timeoutMs = 20_000) {
            repo.pulseSyncCountForTest() > before
        }
    }

    @Test
    fun `login starts the pulse loop`() {
        repo.logout()
        api.serverConversations = emptyList()
        repo.login("token-123")
        await("logged in") { repo.state.value.phase == Phase.CHAT }
        await("pulse running") { repo.isPulseRunningForTest() }
    }

    @Test
    fun `login loads conversations that already exist on the server`() {
        api.serverConversations = listOf("srv-a", "srv-b")
        repo.logout()
        val created = startRequests()

        repo.login("token-123")
        await("server conversations listed") {
            repo.state.value.conversations.map { it.id }.containsAll(listOf("srv-a", "srv-b"))
        }

        assertEquals("login must not spend quota", created, startRequests())
        assertEquals(Screen.LIST, repo.state.value.screen)
        val titles = repo.state.value.conversations.associate { it.id to it.title }
        assertEquals("Judul srv-a", titles["srv-a"])
        assertEquals("Judul srv-b", titles["srv-b"])
    }

    @Test
    fun `the first conversation is created only on request`() {
        val saved = tokens.load()
        assertEquals("c-1", saved?.activeConversationId)
        assertEquals(listOf("c-1"), saved?.conversations?.map { it.id })
        assertEquals("u-1", saved?.userId)
        assertEquals(1, startRequests())
        val lookups = api.calls.filter { it.startsWith("GET /api/v1/app-conversations?ids=") }
        assertTrue("later lookups use the server-assigned id: $lookups", lookups.last().endsWith("ids=c-1"))
    }

    @Test
    fun `messages are sent on the existing conversation`() {
        repo.send("halo agen")
        await("first message sent") { sentCount() == 1 }
        await("first send settled") { !repo.state.value.sending }
        repo.send("pesan kedua")
        await("second message sent") { sentCount() == 2 }

        assertEquals("still one conversation", 1, startRequests())
        val sendCalls = api.calls.filter { it.contains("/send-message") }
        assertEquals(2, sendCalls.size)
        assertTrue(sendCalls.all { it.startsWith("POST /api/v1/app-conversations/c-1/send-message") })
    }

    @Test
    fun `an image attachment is sent as an image content part`() {
        repo.send(
            "",
            listOf(
                OutgoingAttachment(
                    name = "foto.png",
                    mimeType = "image/png",
                    bytes = byteArrayOf(1, 2, 3),
                    isImage = true,
                ),
            ),
        )

        await("attachment sent") { repo.state.value.messages.any { it.mine && it.state == SendState.SENT } }
        val body = api.sendBodies.last()
        assertTrue(body.contains("\"type\":\"image\""))
        assertTrue(body.contains("data:image/png;base64,"))
        assertTrue(repo.state.value.messages.any { it.text == "Lampiran" && it.mine })
    }

    @Test
    fun `server echo replaces the optimistic bubble and the agent reply shows up`() {
        repo.send("halo agen")
        await("agent reply visible") { repo.state.value.messages.any { it.text == "balasan c-1" } }
        await("echo replaced the local bubble") {
            repo.state.value.messages.any { it.id == "srv-c-1-user-1" } &&
                repo.state.value.messages.none { it.id.startsWith("local-") }
        }

        val mine = repo.state.value.messages.filter { it.text == "halo agen" }
        assertEquals(1, mine.size)
        assertEquals("srv-c-1-user-1", mine.first().id)
        assertTrue(repo.state.value.messages.none { it.id.startsWith("local-") })
        assertEquals("finished", repo.state.value.executionStatus)
    }

    @Test
    fun `a tool event after an error status puts the header back to running`() {
        api.lateEvents = listOf(
            """{"id":"late-error","kind":"ConversationStateUpdateEvent","source":"environment",""" +
                """"timestamp":"2026-11-25T00:02:01","key":"execution_status","value":"error"}""",
            """{"id":"late-tool","kind":"ActionEvent","source":"agent",""" +
                """"timestamp":"2026-11-25T00:02:02","summary":"Menjalankan perintah",""" +
                """"tool_name":"terminal","action":{"command":"ls"}}""",
        )

        runBlocking { repo.syncNow() }

        await("tool progress") { repo.state.value.agentProgress?.phase == AgentRunPhase.TOOL }
        assertEquals("running", repo.state.value.executionStatus)
    }

    @Test
    fun `a new conversation reuses the account sandbox and joins the list`() {
        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }

        assertEquals(listOf("c-2", "c-1"), repo.state.value.conversations.map { it.id })
        assertEquals("c-2", tokens.load()?.activeConversationId)
        assertEquals(2, startRequests())
        val bodies = api.startBodies.toList()
        assertTrue(
            "the new conversation must reuse the active sandbox: $bodies",
            bodies.last().contains("\"sandbox_id\":\"s-1\""),
        )
        assertTrue(
            "a new conversation must not claim an existing id: $bodies",
            bodies.all { it.contains("\"conversation_id\":null") },
        )
    }

    @Test
    fun `memory settings come from the account`() {
        await("memory settings loaded") { repo.state.value.memoryContext.isNotEmpty() }
        assertTrue(repo.state.value.memoryEnabled)
        assertEquals("pengguna menyukai jawaban ringkas", repo.state.value.memoryContext)
    }

    @Test
    fun `turning memory off posts the setting and follows the server`() {
        repo.setMemoryEnabled(false)
        await("setting stored") { api.settingsBodies.isNotEmpty() }
        assertTrue(
            "partial payload: ${api.settingsBodies}",
            api.settingsBodies.last().contains("\"enable_memory_context\":false"),
        )
        await("state follows") { !repo.state.value.memoryEnabled }
    }

    @Test
    fun `the switch flips before the server answers`() {
        api.settingsDelayMs = 600

        repo.setMemoryEnabled(false)

        // No waiting: the switch must already show the new value.
        assertTrue("switch reacted immediately", !repo.state.value.memoryEnabled)
        await("server confirms") { !repo.state.value.memoryBusy }
    }

    @Test
    fun `rapid memory toggles settle on the last choice`() {
        repo.setMemoryEnabled(false)
        repo.setMemoryEnabled(true)

        await("request sent") { api.settingsBodies.isNotEmpty() }
        await("worker idle") { !repo.state.value.memoryBusy }

        assertTrue("switch shows the last tap", repo.state.value.memoryEnabled)
        assertTrue(
            "server agrees with the switch: ${api.settingsBodies}",
            api.memoryEnabled,
        )
    }

    @Test
    fun `a failed memory update is rolled back`() {
        api.settingsPostFails = true
        repo.setMemoryEnabled(false)
        await("banner shown") { repo.state.value.banner?.contains("Gagal") == true }
        assertTrue("switch stays on", repo.state.value.memoryEnabled)
        assertTrue(!repo.state.value.memoryBusy)
    }

    @Test
    fun `long history loads every page in chronological order`() {
        api.historyTexts = (1..7).map { "lama $it" }
        api.pageSize = 3

        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }
        await("every page merged") {
            repo.state.value.messages.count { it.text.startsWith("lama ") } == 7
        }

        val history = repo.state.value.messages.filter { it.text.startsWith("lama ") }.map { it.text }
        assertEquals("pages must not be stitched out of order", (1..7).map { "lama $it" }, history)
        val stamps = repo.state.value.messages.map { it.timestampMs }
        assertEquals("the whole list is chronological", stamps.sorted(), stamps)
    }

    @Test
    fun `a cursor without a cache reloads the whole history`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seeded = TokenStore(context, MemorySecretBox())
        seeded.save(
            TokenStore.Profile(
                token = "token-123",
                userId = "u-1",
                conversations = listOf(
                    dev.rollink.chat.domain.ConversationMeta(
                        id = "c-1",
                        title = "Lama",
                        lastEventTs = 9_999_999_999_999,
                    ),
                ),
                activeConversationId = "c-1",
                cursorVersion = 2,
            ),
        )
        api.historyTexts = listOf("lama satu", "lama dua")

        val fresh = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = seeded,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        fresh.start()

        await("history reloaded despite the stale cursor") {
            fresh.state.value.messages.count { it.text.startsWith("lama ") } == 2
        }
    }

    @Test
    fun `a draft typed just before switching stays with its own conversation`() {
        await("c-1 ready") { repo.state.value.activeConversationId == "c-1" }

        // Typed, then switched away inside the 500 ms debounce window.
        repo.setDraft("untuk c-1")
        repo.newConversation()
        await("c-2 active") { repo.state.value.activeConversationId == "c-2" }

        await("c-1 kept its own draft") {
            repo.state.value.conversations.any { it.id == "c-1" && it.draft == "untuk c-1" }
        }
        assertTrue(
            "the draft must not leak onto the other conversation: " +
                repo.state.value.conversations.map { it.id to it.draft },
            repo.state.value.conversations.none { it.id == "c-2" && it.draft == "untuk c-1" },
        )
    }

    @Test
    fun `a single 401 does not sign the user out`() {
        api.unauthorizedOnceOnEvents = true

        kotlinx.coroutines.runBlocking { repo.syncNow() }

        await("a retry hint is shown") {
            repo.state.value.banner?.contains("menolak sesi sementara") == true
        }
        assertEquals(
            "a hiccup must not wipe the token",
            Phase.CHAT,
            repo.state.value.phase,
        )
        assertTrue("the session must still be usable", repo.isSignedIn())
    }

    @Test
    fun `older messages can be loaded on demand`() {
        api.historyTexts = (1..1_501).map { "sejarah $it" }
        runBlocking { repo.syncNow() }
        await("history stored") { repo.state.value.messages.size >= 1_500 }

        // Re-open so the screen applies its bounded window to the stored history. Switching
        // away first is required: opening the conversation that is already active is a no-op.
        repo.newConversation()
        await("switched away") { repo.state.value.activeConversationId == "c-2" }
        repo.openConversation("c-1")
        await("window applied") { repo.state.value.moreHistoryAvailable }

        val before = repo.state.value.messages.size
        repo.loadOlderMessages()
        val deadline = System.currentTimeMillis() + 3_000
        while (System.currentTimeMillis() < deadline && repo.state.value.messages.size == before) {
            Thread.sleep(25)
        }
        val dir = java.io.File(context.filesDir, "chat")
        assertTrue(
            "loadOlder did nothing: before=$before after=${repo.state.value.messages.size} " +
                "more=${repo.state.value.moreHistoryAvailable} " +
                "files=${dir.listFiles()?.joinToString { "${it.name}:${it.readLines().size}" }}",
            repo.state.value.messages.size > before,
        )
        assertFalse(
            "after loading everything the offer must disappear",
            repo.state.value.moreHistoryAvailable,
        )
    }

    @Test
    fun `a double tap on send delivers the message once`() {
        repo.send("halo agen")
        repo.send("halo agen")

        await("delivered") { api.sent["c-1"]?.contains("halo agen") == true }
        // Give a second delivery the chance to show up before asserting the count.
        Thread.sleep(500)
        assertEquals(
            "the same message must not be delivered twice: ${api.sent["c-1"]}",
            1,
            api.sent["c-1"]?.count { it == "halo agen" } ?: 0,
        )
    }

    @Test
    fun `a message kept by the agent's identical text is not deleted`() {
        // The server accepted the message but its echo never arrived, so the bubble stays
        // optimistic; later the agent itself says the same word.
        api.suppressSendEcho = true
        repo.send("ok")
        await("local bubble delivered") {
            repo.state.value.messages.any {
                it.id.startsWith("local-") && it.text == "ok" && it.state == SendState.SENT
            }
        }

        api.historyByConversation = mapOf("c-1" to listOf("ok"))
        kotlinx.coroutines.runBlocking { repo.syncNow() }

        await("agent message arrived") {
            repo.state.value.messages.any { !it.id.startsWith("local-") && it.text == "ok" }
        }
        assertTrue(
            "the user's own message disappeared: " +
                repo.state.value.messages.map { "${it.id}/${it.state}/${it.text}" },
            repo.state.value.messages.any {
                it.id.startsWith("local-") && it.text == "ok" && it.state == SendState.SENT
            },
        )
    }

    @Test
    fun `a failed delete keeps the conversation and explains itself`() {
        api.deleteFails = true
        val id = repo.state.value.activeConversationId ?: "c-1"

        repo.deleteConversation(id)

        await("banner explains the failure") {
            repo.state.value.banner?.contains("Gagal menghapus") == true
        }
        assertTrue(
            "a row the server still has must stay in the list",
            repo.state.value.conversations.any { it.id == id },
        )
    }

    @Test
    fun `logging out removes the stored transcripts`() {
        await("history stored") { repo.state.value.messages.isNotEmpty() }
        val dir = java.io.File(context.filesDir, "chat")
        assertTrue("precondition: history exists", dir.exists() && dir.listFiles()?.isNotEmpty() == true)

        repo.logout()

        assertTrue(
            "signed-out device kept the transcripts: ${dir.list()?.toList()}",
            !dir.exists() || dir.listFiles().orEmpty().isEmpty(),
        )
    }

    @Test
    fun `a draft survives leaving and reopening the conversation`() {
        await("first conversation ready") { repo.state.value.activeConversationId == "c-1" }

        repo.setDraft("setengah kalimat")
        // The save is debounced, so wait for the store rather than for the in-memory state.
        await("draft saved") {
            repo.state.value.conversations.any { it.id == "c-1" && it.draft == "setengah kalimat" }
        }

        repo.showList()

        repo.openConversation("c-1")
        await("draft restored") { repo.state.value.draft == "setengah kalimat" }
    }

    @Test
    fun `a refresh of the conversation list does not drop the draft`() {
        await("first conversation ready") { repo.state.value.activeConversationId == "c-1" }
        repo.setDraft("jangan hilang")
        await("draft saved") {
            repo.state.value.conversations.any { it.id == "c-1" && it.draft == "jangan hilang" }
        }

        // Going back to the list refreshes it from the server; that merge used to rebuild every
        // row without the draft and silently throw the typing away.
        api.serverConversations = listOf("c-1")
        repo.showList()
        await("list refreshed from the server without dropping the draft") {
            repo.state.value.conversations.any {
                it.id == "c-1" && it.title == "Judul c-1" && it.draft == "jangan hilang"
            }
        }

        repo.openConversation("c-1")
        await("draft survived the list refresh") { repo.state.value.draft == "jangan hilang" }
    }

    @Test
    fun `pinned conversations sort first and survive a server refresh`() {
        await("first conversation ready") { repo.state.value.activeConversationId == "c-1" }
        repo.newConversation()
        await("second conversation ready") { repo.state.value.activeConversationId == "c-2" }

        repo.setPinned("c-1", true)

        assertEquals("c-1", repo.state.value.conversations.first().id)
        assertTrue(repo.state.value.conversations.first().pinned)

        api.serverConversations = listOf("c-1", "c-2")
        repo.showList()
        await("refresh keeps the pin") {
            repo.state.value.conversations.firstOrNull()?.let { it.id == "c-1" && it.pinned } == true
        }
    }

    @Test
    fun `archived conversations stay stored and can be restored`() {
        await("first conversation ready") { repo.state.value.activeConversationId == "c-1" }

        repo.setArchived("c-1", true)
        assertTrue(repo.state.value.conversations.first { it.id == "c-1" }.archived)

        repo.setArchived("c-1", false)
        assertFalse(repo.state.value.conversations.first { it.id == "c-1" }.archived)
    }

    @Test
    fun `drafts are kept per conversation`() {
        await("first conversation ready") { repo.state.value.activeConversationId == "c-1" }
        repo.setDraft("untuk c-1")
        await("first draft saved") {
            repo.state.value.conversations.any { it.id == "c-1" && it.draft == "untuk c-1" }
        }

        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }
        assertTrue("a fresh conversation starts empty", repo.state.value.draft.isEmpty())

        repo.setDraft("untuk c-2")
        await("second draft saved") {
            repo.state.value.conversations.any { it.id == "c-2" && it.draft == "untuk c-2" }
        }

        repo.openConversation("c-1")
        runCatching {
            await("c-1 draft back", timeoutMs = 1500) { repo.state.value.draft == "untuk c-1" }
        }.onFailure {
            println("DEBUG drafts state=" + repo.state.value.conversations.map { "${it.id}=${it.draft}" })
            println("DEBUG profile=" + tokens.load()?.conversations?.map { "${it.id}=${it.draft}" })
            println("DEBUG active=${repo.state.value.activeConversationId} draft='${repo.state.value.draft}'")
            throw it
        }
        repo.openConversation("c-2")
        await("c-2 draft back") { repo.state.value.draft == "untuk c-2" }
    }

    @Test
    fun `conversations keep separate memories`() {
        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }
        await("second reply") { repo.state.value.messages.any { it.text == "balasan c-2" } }

        repo.openConversation("c-1")
        await("first conversation active") { repo.state.value.activeConversationId == "c-1" }
        await("first reply") { repo.state.value.messages.any { it.text == "balasan c-1" } }
        assertTrue(
            "c-2 history must not leak into c-1: ${repo.state.value.messages.map { it.text }}",
            repo.state.value.messages.none { it.text == "balasan c-2" },
        )

        repo.openConversation("c-2")
        await(
            "back on second: active=${repo.state.value.activeConversationId} " +
                "convs=${repo.state.value.conversations.map { it.id }} calls=${api.calls}",
        ) { repo.state.value.activeConversationId == "c-2" }
        await("second reply again") { repo.state.value.messages.any { it.text == "balasan c-2" } }
        assertTrue(repo.state.value.messages.none { it.text == "balasan c-1" })
    }

    @Test
    fun `the list activity count matches the latest transcript run`() {
        api.serverConversations = listOf("c-1")
        api.activityTexts = listOf("membaca berkas", "menjalankan tes")
        repo.logout()
        repo.login("token-123")

        await("activity run loaded") {
            repo.state.value.messages.count { it.kind == MessageKind.ACTIVITY } == 2
        }
        await("list count matches the chip") {
            repo.state.value.conversations.first { it.id == "c-1" }.activityCount == 2
        }
        val meta = repo.state.value.conversations.first { it.id == "c-1" }
        assertEquals(2, meta.activityCount)
        assertEquals("echo menjalankan tes", meta.lastActivityDetail)
    }

    @Test
    fun `a final reply with string content still shows after a tool activity`() {
        api.serverConversations = listOf("c-1")
        api.activityTexts = listOf("Push wave 1 main to origin")
        // The shape production sent: llm_message.content is a plain string, not a parts array.
        api.extraEvents = listOf(
            """{"id":"final-c-1","kind":"MessageEvent","source":"agent",""" +
                """"timestamp":"2026-11-27T09:00:00Z",""" +
                """"llm_message":{"role":"assistant","content":"Wave 1 sudah terkirim."}}""",
        )
        repo.logout()
        repo.login("token-123")

        await("the tool activity is a chip") {
            repo.state.value.messages.any { it.kind == MessageKind.ACTIVITY }
        }
        await(
            "the final answer must be a bubble, messages=" +
                "${repo.state.value.messages.map { it.kind to it.text }}",
        ) { repo.state.value.messages.any { it.text == "Wave 1 sudah terkirim." } }
        assertTrue(
            "the answer is a chat bubble, not another activity row",
            repo.state.value.messages.any {
                it.text == "Wave 1 sudah terkirim." && it.kind != MessageKind.ACTIVITY
            },
        )
    }

    @Test
    fun `deleting a conversation removes it locally and on the server`() {
        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }

        repo.deleteConversation("c-2")
        await(
            "removed from list: convs=${repo.state.value.conversations.map { it.id }} " +
                "calls=${api.calls}",
        ) { repo.state.value.conversations.none { it.id == "c-2" } }
        assertEquals("c-1", repo.state.value.activeConversationId)
        assertTrue(
            "DELETE was issued: ${api.calls}",
            api.calls.any { it == "DELETE /api/v1/app-conversations/c-2" },
        )
        assertEquals(listOf("c-1"), tokens.load()?.conversations?.map { it.id })
    }

    @Test
    fun `deleting several conversations removes them locally and on the server`() {
        repo.newConversation()
        await("second conversation ready") {
            repo.state.value.activeConversationId == "c-2" && !repo.state.value.creating
        }
        repo.newConversation()
        await("third conversation ready") {
            repo.state.value.activeConversationId == "c-3" && !repo.state.value.creating
        }

        repo.deleteConversations(setOf("c-2", "c-3"))

        await(
            "batch removed: convs=${repo.state.value.conversations.map { it.id }} calls=${api.calls}",
        ) { repo.state.value.conversations.none { it.id == "c-2" || it.id == "c-3" } }
        assertEquals("c-1", repo.state.value.activeConversationId)
        val deletes = api.calls.filter { it.startsWith("DELETE /api/v1/app-conversations/") }
        assertEquals(
            "the active conversation is deleted last: $deletes",
            listOf(
                "DELETE /api/v1/app-conversations/c-2",
                "DELETE /api/v1/app-conversations/c-3",
            ),
            deletes,
        )
        assertEquals(listOf("c-1"), tokens.load()?.conversations?.map { it.id })
    }

    @Test
    fun `a partially failed batch keeps only the conversation the server still owns`() {
        repo.newConversation()
        await("second conversation ready") {
            repo.state.value.activeConversationId == "c-2" && !repo.state.value.creating
        }
        repo.newConversation()
        await("third conversation ready") {
            repo.state.value.activeConversationId == "c-3" && !repo.state.value.creating
        }
        api.deleteFailIds = setOf("c-3")

        repo.deleteConversations(setOf("c-2", "c-3"))

        await("successful row removed") {
            repo.state.value.conversations.none { it.id == "c-2" }
        }
        assertTrue(
            "a row the server still has must stay in the list",
            repo.state.value.conversations.any { it.id == "c-3" },
        )
        await("banner explains the partial failure") {
            repo.state.value.banner?.contains("Gagal menghapus") == true
        }
        assertEquals("c-3", repo.state.value.activeConversationId)
        assertEquals(listOf("c-3", "c-1"), tokens.load()?.conversations?.map { it.id })
    }

    @Test
    fun `sending clears the composer before the server answers`() {
        api.sendDelayMs = 2_000
        repo.setDraft("halo")
        await("draft stored") { repo.state.value.draft == "halo" }

        repo.send("halo")

        assertTrue("composer must clear immediately", repo.state.value.draft.isEmpty())
        await("the optimistic bubble is still sending while the server is held") {
            repo.state.value.messages.any { it.text == "halo" && it.state == SendState.SENDING }
        }
    }

    @Test
    fun `a failed send does not leave the text in the composer`() {
        api.failNextSend(500)
        repo.setDraft("pesan gagal")
        await("draft stored") { repo.state.value.draft == "pesan gagal" }

        repo.send("pesan gagal")

        assertTrue("composer must clear even when the send fails", repo.state.value.draft.isEmpty())
        await("failed bubble remains resendable") {
            repo.state.value.messages.any { it.text == "pesan gagal" && it.state == SendState.FAILED }
        }
    }

    @Test
    fun `conflict 409 resumes the sandbox and retries`() {
        api.failNextSend(409)
        repo.send("setelah resume")
        await("message sent after resume", 30_000) { sentCount() == 1 }
        assertTrue("sandbox resume was called; calls=${api.calls}", api.resumed)
    }

    @Test
    fun `a resume stops polling once the user opens another conversation`() {
        repo.newConversation()
        await("c-2 ready") {
            repo.state.value.activeConversationId == "c-2" && !repo.state.value.creating
        }

        api.paused = true
        api.resumeDelayMs = 1_500
        repo.openConversation("c-1")
        await("resume started; calls=${api.calls}") {
            api.calls.any { it.contains("POST /api/v1/sandboxes/") }
        }

        // c-2 is healthy; only the in-flight c-1 resume is slow.
        api.paused = false
        repo.openConversation("c-2")
        await("c-2 chosen") { repo.state.value.activeConversationId == "c-2" }
        val fetchesBefore = api.calls.count { it.contains("GET /api/v1/app-conversations?ids=c-1") }
        Thread.sleep(2_500)

        assertEquals(
            "the old conversation must not keep polling after the switch",
            fetchesBefore,
            api.calls.count { it.contains("GET /api/v1/app-conversations?ids=c-1") },
        )
        assertEquals("c-2", repo.state.value.activeConversationId)
    }

    @Test
    fun `gone 410 marks the message failed and offers a new session`() {
        api.failNextSend(410)
        repo.send("pesan yang hilang")
        await("message failed") {
            repo.state.value.messages.any { it.text == "pesan yang hilang" && it.state == SendState.FAILED }
        }
        assertTrue(repo.state.value.banner?.contains("sesi baru") == true)
        // B-7: the screen reads a field, not the banner text, so a wording change cannot
        // silently disable the "start a new session" action.
        assertTrue("a gone conversation must be flagged", repo.state.value.conversationGone)
    }

    @Test
    fun `a 401 asks the server once before it is trusted`() {
        api.unauthorizedOnceOnEvents = true
        val probesBefore = api.calls.count { it.contains("/users/me") }

        runBlocking { repo.syncNow() }

        await("the session is kept") {
            repo.state.value.banner?.contains("menolak sesi sementara") == true
        }
        assertEquals(
            "exactly one /users/me probe must confirm the 401; calls=${api.calls}",
            1,
            api.calls.count { it.contains("/users/me") } - probesBefore,
        )
        assertEquals("a hiccup must not sign the user out", Phase.CHAT, repo.state.value.phase)
        assertTrue("the session must still be usable", repo.isSignedIn())
    }

    @Test
    fun `a 401 confirmed by the probe signs the user out and clears the token`() {
        api.unauthorizedOnceOnEvents = true
        api.meUnauthorized = true

        runBlocking { repo.syncNow() }

        await("signed out after the second 401") { repo.state.value.phase == Phase.AUTH }
        assertFalse("a dead session must not stay usable", repo.isSignedIn())
        assertNull("the token must not survive a confirmed 401", tokens.load())
    }

    @Test
    fun `a conversation created while the user switched away does not steal the screen`() {
        await("c-1 settled") { repo.state.value.activeConversationId == "c-1" && !repo.state.value.creating }
        repo.newConversation()
        // `creating` clears only after the activation finishes, and a second tap is ignored
        // while it is still set.
        await("c-2 settled") { repo.state.value.activeConversationId == "c-2" && !repo.state.value.creating }

        // The third conversation takes its time, like a cold sandbox.
        api.startTasksReady = false
        val pollsBefore = api.calls.count { it.contains("/start-tasks") }
        repo.newConversation()
        await("setup polling; calls=${api.calls}") {
            api.calls.count { it.contains("/start-tasks") } > pollsBefore
        }

        repo.openConversation("c-1")
        await("c-1 chosen") {
            repo.state.value.activeConversationId == "c-1" && repo.state.value.screen == Screen.CHAT
        }

        api.startTasksReady = true
        await("c-3 listed; conversations=${repo.state.value.conversations.map { it.id }}") {
            repo.state.value.conversations.any { it.id == "c-3" }
        }
        Thread.sleep(2_000) // a wrong activation would land here

        assertEquals(
            "the user's choice must win over the finished setup",
            "c-1",
            repo.state.value.activeConversationId,
        )
        assertEquals("c-1", repo.state.value.conversationId)
        assertEquals(Screen.CHAT, repo.state.value.screen)
        assertTrue(
            "the new conversation must not be lost",
            repo.state.value.conversations.any { it.id == "c-3" },
        )
    }

    private fun sentCount(): Int = repo.state.value.messages.count { it.mine && it.state == SendState.SENT }

    private fun startRequests(): Int = api.calls.count { it == "POST /api/v1/app-conversations" }

    @Test
    fun `switching conversation shows the new history and never the old one`() {
        api.historyByConversation = mapOf(
            "c-1" to listOf("riwayat satu"),
            "c-2" to listOf("riwayat dua"),
        )
        // setUp already opened c-1; create the second one so both exist in the list.
        repo.newConversation()
        await("c-2 ready") { repo.state.value.activeConversationId == "c-2" }

        repo.openConversation("c-1")
        await("c-1 history") { repo.state.value.messages.any { it.text == "riwayat satu" } }

        repo.openConversation("c-2")

        // The tap itself must clear the transcript: old text under a new title is a lie.
        assertTrue(
            "old transcript still on screen: ${repo.state.value.messages.map { it.text }}",
            repo.state.value.messages.none { it.text == "riwayat satu" },
        )
        await("c-2 history") { repo.state.value.messages.any { it.text == "riwayat dua" } }
        assertTrue(repo.state.value.messages.none { it.text == "riwayat satu" })
    }

    @Test
    fun `a slow answer for the previous conversation cannot leak into the new one`() {
        api.historyByConversation = mapOf(
            "c-1" to listOf("bocor dari satu"),
            "c-2" to listOf("milik dua"),
        )
        repo.newConversation()
        await("c-2 ready") { repo.state.value.activeConversationId == "c-2" }
        repo.openConversation("c-1")
        await("c-1 loaded") { repo.state.value.messages.any { it.text == "bocor dari satu" } }

        // A sync for c-1 that answers only after the user has moved on, carrying an event
        // this device has never stored — exactly what leaks in the real bug.
        api.eventsDelayMs = mapOf("c-1" to 900L)
        val slow = Thread { kotlinx.coroutines.runBlocking { repo.syncNow() } }
        slow.start()
        Thread.sleep(200)
        api.addServerMessage("c-1", "bocor dari satu")
        Thread.sleep(100)
        repo.openConversation("c-2")

        await("c-2 loaded") { repo.state.value.messages.any { it.text == "milik dua" } }
        slow.join(4_000)

        assertTrue(
            "stale answer leaked into the transcript: ${repo.state.value.messages.map { it.text }}",
            repo.state.value.messages.none { it.text == "bocor dari satu" },
        )
        val stored = runBlocking { EventStore(context, "c-2").load() }.map { it.text }
        assertTrue("c-2 store was polluted: $stored", stored.none { it == "bocor dari satu" })
    }

    @Test
    fun `a list refresh started before a switch cannot restore the old title`() {
        api.historyByConversation = mapOf(
            "c-1" to listOf("isi satu"),
            "c-2" to listOf("isi dua"),
        )
        repo.newConversation()
        await("c-2 ready") { repo.state.value.activeConversationId == "c-2" }
        api.serverConversations = listOf("c-1", "c-2")
        repo.showList()
        await("titles from server") {
            repo.state.value.conversations.any { it.id == "c-1" && it.title == "Judul c-1" }
        }

        // A refresh that answers only after the user opened the other conversation.
        api.listDelayMs = 800
        repo.showList()
        Thread.sleep(200)
        repo.openConversation("c-1")
        await("c-1 active") { repo.state.value.activeConversationId == "c-1" }
        Thread.sleep(1_400)

        val state = repo.state.value
        assertEquals("c-1", state.activeConversationId)
        assertEquals(
            "header would show the wrong conversation",
            "Judul c-1",
            state.conversations.first { it.id == state.activeConversationId }.title,
        )
    }

    @Test
    fun `a sent message echoed twice under different labels is shown once`() {
        api.echoAsAgent = true
        repo.openConversation("c-1")
        await("conversation ready") { repo.state.value.messages.isNotEmpty() }

        repo.send("halo")

        await("echo arrived") { api.sent["c-1"]?.contains("halo") == true }
        Thread.sleep(500)

        assertEquals(
            "one bubble, whichever label the echo carries",
            1,
            repo.state.value.messages.count { it.text == "halo" },
        )
    }

    @Test
    fun `the same message delivered twice is shown once`() {
        api.duplicateEvents = true
        api.historyByConversation = mapOf("c-1" to listOf("halo", "apa kabar"))

        repo.openConversation("c-1")
        await("history loaded") {
            repo.state.value.messages.count { it.text == "halo" } == 1 &&
                repo.state.value.messages.count { it.text == "apa kabar" } == 1
        }
        // Give the duplicate a chance to arrive late before asserting the count.
        Thread.sleep(400)

        assertEquals(
            "each message exactly once",
            listOf("halo", "apa kabar"),
            repo.state.value.messages.map { it.text }.filter { it == "halo" || it == "apa kabar" },
        )
    }

    @Test
    fun `a renamed conversation keeps its title after a list refresh`() {
        // The server still answers with its own title ("Judul c-1") for the same id.
        api.serverConversations = mutableListOf("c-1")
        repo.renameConversation("c-1", "Riset harga kopi")
        assertEquals("Riset harga kopi", repo.state.value.conversations.first { it.id == "c-1" }.title)

        api.requestLog.clear()
        repo.showList()
        await("list requested again") { api.requestLog.any { it == "list" } }
        // Give the merge a moment to land before checking that it changed nothing.
        Thread.sleep(500)
        assertEquals(
            "the server title must not win over the chosen one",
            "Riset harga kopi",
            repo.state.value.conversations.first { it.id == "c-1" }.title,
        )
    }

    @Test
    fun `a message sent on a brand new conversation appears once`() {
        // First install: the profile knows nothing yet, so this is a cold conversation.
        repo.logout()
        repo.login("token-123")
        await("signed in") { repo.state.value.phase == Phase.CHAT }
        repo.newConversation()
        await("new conversation active") { repo.state.value.activeConversationId == "c-2" }

        repo.send("halo dunia")
        await("delivered") {
            repo.state.value.messages.any { it.text == "halo dunia" && it.state == SendState.SENT }
        }
        await("server echo absorbed", timeoutMs = 8_000) {
            repo.state.value.messages.count { it.text == "halo dunia" } == 1 &&
                repo.state.value.messages.none { it.id.startsWith("local-") }
        }

        assertEquals(
            "the server received exactly one message",
            listOf("halo dunia"),
            api.sent["c-2"],
        )
        assertEquals(
            "one bubble on screen",
            1,
            repo.state.value.messages.count { it.text == "halo dunia" },
        )
    }

    @Test
    fun `a long history paints its newest page before the rest arrives`() {
        // c-2 is created here, so it has no cache: its first activation is a cold backfill.
        api.historyByConversation = mapOf("c-2" to (1..1_800).map { "pesan $it" })
        api.eventsDelayMs = mapOf("c-2" to 60L)
        repo.newConversation()
        await("first message on screen", timeoutMs = 60_000) {
            repo.state.value.messages.isNotEmpty()
        }

        val pagesBeforeFirstMessage = api.requestLog.count { it == "events:c-2" }
        // The point is progressive painting, not an exact page count: the first page must be
        // on screen long before the 20-page backfill finishes, even on a loaded machine.
        assertTrue(
            "waited for $pagesBeforeFirstMessage of 20 pages before showing anything",
            pagesBeforeFirstMessage < 10,
        )
        await("whole history", timeoutMs = 60_000) { repo.state.value.messages.size >= 1_800 }
        val numbers = repo.state.value.messages.mapNotNull { it.text.removePrefix("pesan ").toIntOrNull() }
        assertEquals("history must stay chronological", (1..1_800).toList(), numbers)
    }

    @Test
    fun `opening another conversation does not wait for the previous download`() {
        api.historyByConversation = mapOf(
            "c-3" to (1..1_800).map { "pesan $it" },
            "c-2" to listOf("isi dua"),
        )
        // c-3 exists on the server but was never opened on this device, so it has no cache.
        api.serverConversations = listOf("c-1", "c-2", "c-3")
        repo.showList()
        await("c-3 listed", timeoutMs = 20_000) {
            repo.state.value.conversations.any { it.id == "c-3" }
        }
        api.requestLog.clear()
        api.eventsDelayMs = mapOf("c-3" to 60L)

        repo.openConversation("c-3")
        await("c-3 download started", timeoutMs = 20_000) {
            api.requestLog.any { it == "events:c-3" }
        }
        repo.openConversation("c-2")
        await("c-2 shows its history", timeoutMs = 20_000) {
            repo.state.value.messages.any { it.text == "isi dua" }
        }

        val firstC2 = api.requestLog.indexOfFirst { it == "events:c-2" }
        val c3PagesBefore = api.requestLog.take(firstC2).count { it == "events:c-3" }
        assertTrue("c-2 waited behind $c3PagesBefore pages of c-3", c3PagesBefore <= 3)
    }

    @Test
    fun `an intent id this account does not own never opens a conversation`() {
        await("first conversation active") { repo.state.value.activeConversationId == "c-1" }
        repo.showList()
        await("list on screen") { repo.state.value.screen == Screen.LIST }
        val before = api.calls.size

        repo.openConversation("c-evil")

        assertEquals("a foreign id must not leave the list", Screen.LIST, repo.state.value.screen)
        assertEquals("c-1", repo.state.value.activeConversationId)
        assertEquals("c-1", repo.state.value.conversationId)
        Thread.sleep(150)
        assertTrue(
            "a foreign id must never reach the server: ${api.calls.drop(before)}",
            api.calls.drop(before).none { it.contains("c-evil") },
        )
    }

    @Test
    fun `an owned conversation id still opens the conversation`() {
        repo.newConversation()
        await("second conversation active") { repo.state.value.activeConversationId == "c-2" }
        val listCallsBefore = api.calls.count { it.contains("/app-conversations/search") }
        repo.showList()
        await("list on screen") { repo.state.value.screen == Screen.LIST }
        await("list request started", timeoutMs = 20_000) {
            api.calls.count { it.contains("/app-conversations/search") } > listCallsBefore
        }
        await("list request settled", timeoutMs = 20_000) { !repo.state.value.listRefreshing }

        repo.openConversation("c-1")

        await("first conversation opened", timeoutMs = 20_000) {
            repo.state.value.screen == Screen.CHAT &&
                repo.state.value.conversationId == "c-1" &&
                !repo.state.value.loadingHistory
        }
    }

    // OPEN-01: a reconnected socket can replay a backlog back-to-back. The cursor must be
    // sealed once for the burst, not once per durable frame, and must still reach disk.
    @Test
    fun `a socket burst persists the cursor once, not once per durable frame`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seals = AtomicInteger(0)
        val box = object : SecretBox {
            override fun seal(plain: String): String {
                seals.incrementAndGet()
                return "sealed:$plain"
            }
            override fun open(sealed: String): String? =
                sealed.removePrefix("sealed:").takeIf { sealed.startsWith("sealed:") }
        }
        val id = "open01-conv"
        val store = TokenStore(context, box, prefsName = "test.open01")
        runBlocking { EventStore(context, id).clear() }
        store.save(
            TokenStore.Profile(
                token = "token-123",
                userId = "u-1",
                conversations = listOf(ConversationMeta(id = id, title = "Socket")),
                activeConversationId = id,
                cursorVersion = 2,
            ),
        )

        val frames = 40
        // Newer than the fake's fixed 2026 status events, so every frame advances the cursor.
        val baseTs = 1_800_000_000L
        val release = CountDownLatch(1)
        api.socketKeys = mapOf(id to "sk-1")
        api.onSocket = { ws, _ ->
            release.await(10, TimeUnit.SECONDS)
            for (i in 1..frames) {
                ws.send(durableFrame("sock-$id-$i", "socket pesan $i", baseTs + i, seq = i))
            }
        }

        val fresh = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        fresh.start()
        awaitSocketConnects(1)
        seals.set(0)
        release.countDown()
        awaitMessages(fresh, frames)

        // Let the meta debounce settle so every pending write has happened.
        Thread.sleep(1_500)
        val writes = seals.get()
        assertTrue("profile sealed $writes times for $frames durable frames", writes <= 10)
        val persisted = store.load()
        val cursor = persisted?.conversations?.firstOrNull { it.id == id }?.lastEventTs ?: 0
        assertTrue("cursor was not persisted: $cursor", cursor >= (baseTs + frames) * 1_000)
    }

    // OPEN-03: an idle session that connects but sends no frame still proves the server is
    // reachable. The reconnect backoff must return to one second instead of growing forever.
    @Test
    fun `socket backoff returns to one second after a connection without frames`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = "open03-conv"
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.open03")
        runBlocking { EventStore(context, id).clear() }
        store.save(
            TokenStore.Profile(
                token = "token-123",
                userId = "u-1",
                conversations = listOf(ConversationMeta(id = id, title = "Socket")),
                activeConversationId = id,
                cursorVersion = 2,
            ),
        )
        api.socketKeys = mapOf(id to "sk-1")
        api.onSocket = { ws, _ ->
            Thread.sleep(50)
            ws.close(1000, "idle")
        }

        val fresh = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        fresh.start()
        awaitSocketConnects(1)
        val baseline = api.socketConnects.get()
        Thread.sleep(6_000)
        val reconnects = api.socketConnects.get() - baseline
        assertTrue(
            "only $reconnects reconnects in 6 s: the backoff never returned to 1 s",
            reconnects >= 3,
        )
    }

    // #17: a send that fails while the device is offline must stay in the durable outbox and
    // be delivered by the automatic retry once the network is back.
    @Test
    fun `a network failure keeps the message in the outbox and retries automatically`() {
        val (deadUrl, port) = closedPortUrl()
        val id = "c-retry"
        runBlocking { EventStore(context, id).clear() }
        val profile = TokenStore.Profile(
            token = "token-123",
            userId = "u-1",
            profileId = "retry-profile",
            conversations = listOf(ConversationMeta(id = id, title = "Retry")),
            activeConversationId = id,
            cursorVersion = 2,
        )
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.retry").apply { save(profile) }
        repo = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = deadUrl),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        repo.start()
        await("start reports offline", 20_000) { !repo.state.value.restHealthy }

        repo.send("pesan offline")
        await("message waits in the outbox") {
            repo.state.value.messages.any { it.text == "pesan offline" && it.state == SendState.PENDING }
        }
        assertTrue(
            "the outbox must persist the pending message",
            runBlocking { OutboxStore(context, "retry-profile").load() }.isNotEmpty(),
        )
        assertEquals("nothing may reach the server yet", 0, api.sent[id]?.size ?: 0)
        val revived = MockWebServer()
        revived.dispatcher = api
        revived.start(port)
        try {
            repo.onNetworkAvailable()
            await("the outbox retry delivered the message", 30_000) {
                repo.state.value.messages.any { it.text == "pesan offline" && it.state == SendState.SENT }
            }
            assertEquals(1, api.sent[id]?.count { it == "pesan offline" } ?: 0)
            assertTrue(runBlocking { OutboxStore(context, "retry-profile").load() }.isEmpty())
        } finally {
            revived.shutdown()
        }
    }

    // #17: a pending entry written before a process death must be replayed on the next start.
    @Test
    fun `a pending outbox entry is delivered after a cold start`() {
        val id = "c-restart"
        runBlocking { EventStore(context, id).clear() }
        val profile = TokenStore.Profile(
            token = "token-123",
            userId = "u-1",
            profileId = "restart-profile",
            conversations = listOf(ConversationMeta(id = id, title = "Restart")),
            activeConversationId = id,
            cursorVersion = 2,
        )
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.restart").apply { save(profile) }
        runBlocking {
            OutboxStore(context, "restart-profile").upsert(
                OutboxEntry(
                    clientId = "restart-1",
                    conversationId = id,
                    text = "pulih",
                    createdAt = System.currentTimeMillis() - 5_000,
                ),
            )
        }
        repo = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        repo.start()

        await("restored message delivered", 25_000) {
            repo.state.value.messages.any { it.text == "pulih" && it.state == SendState.SENT }
        }
        assertEquals(1, api.sent[id]?.count { it == "pulih" } ?: 0)
        assertTrue(runBlocking { OutboxStore(context, "restart-profile").load() }.isEmpty())
    }

    // #17: the idempotency key protects a restart that happened after the server accepted the
    // message but before the client could drop the outbox row.
    @Test
    fun `a restored entry already on the server is not sent again`() {
        val id = "c-dedup"
        runBlocking { EventStore(context, id).clear() }
        api.sent[id] = CopyOnWriteArrayList(listOf("halo"))
        val profile = TokenStore.Profile(
            token = "token-123",
            userId = "u-1",
            profileId = "dedup-profile",
            conversations = listOf(ConversationMeta(id = id, title = "Dedup")),
            activeConversationId = id,
            cursorVersion = 2,
        )
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.dedup").apply { save(profile) }
        runBlocking {
            OutboxStore(context, "dedup-profile").upsert(
                OutboxEntry(
                    clientId = "dedup-1",
                    conversationId = id,
                    text = "halo",
                    createdAt = Instant.parse("2026-11-25T00:01:00Z").toEpochMilli(),
                ),
            )
        }
        repo = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        repo.start()

        await("server copy shown") { repo.state.value.messages.any { it.text == "halo" } }
        Thread.sleep(1_500)
        assertEquals(
            "the same message must not be sent a second time",
            0,
            api.calls.count { it.contains("/send-message") },
        )
        assertTrue(runBlocking { OutboxStore(context, "dedup-profile").load() }.isEmpty())
        assertEquals(1, repo.state.value.messages.count { it.text == "halo" })
    }

    // #31: a cold start with no network used to stop at fetchConversation() == null and show
    // "percakapan tidak ada". It must report offline and reconnect when the network returns.
    @Test
    fun `a cold start without network does not claim the conversation is missing`() {
        val (deadUrl, port) = closedPortUrl()
        val id = "c-offline"
        val profile = TokenStore.Profile(
            token = "token-123",
            userId = "u-1",
            profileId = "offline-profile",
            conversations = listOf(ConversationMeta(id = id, title = "Offline")),
            activeConversationId = id,
            cursorVersion = 2,
        )
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.offline").apply { save(profile) }
        repo = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = deadUrl),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
        )
        repo.start()

        await("offline is reported", 20_000) {
            !repo.state.value.restHealthy && repo.state.value.connection == Connection.OFFLINE
        }
        assertFalse("offline must not look deleted", repo.state.value.conversationGone)
        assertFalse(
            "a network failure must not say the conversation is gone: ${repo.state.value.banner}",
            repo.state.value.banner?.contains("Percakapan ini tidak ada") == true,
        )
        assertFalse("the history spinner must stop", repo.state.value.loadingHistory)

        val revived = MockWebServer()
        revived.dispatcher = api
        revived.start(port)
        try {
            repo.onNetworkAvailable()

            await("reconnected and loaded the conversation", 30_000) {
                repo.state.value.conversationId == id &&
                    repo.state.value.sandboxStatus == "RUNNING" &&
                    repo.state.value.messages.any { it.text == "balasan $id" }
            }
            assertTrue(repo.state.value.restHealthy)
        } finally {
            revived.shutdown()
        }
    }

    // #27: a 429 must become typed state, not just an "HTTP 429" banner.
    @Test
    fun `a rate limited send exposes typed quota state`() {
        api.failNextSend(429)
        repo.send("kena batas")

        await("message failed") {
            repo.state.value.messages.any { it.text == "kena batas" && it.state == SendState.FAILED }
        }
        val limit = repo.state.value.rateLimit
        assertNotNull("a 429 must produce typed state", limit)
        assertEquals(429, limit!!.httpCode)
        assertEquals(RateLimitKind.RATE_LIMITED, limit.kind)
        assertTrue("the message must be explained", limit.message.isNotBlank())
        assertEquals(
            limit.message,
            repo.state.value.messages.first { it.text == "kena batas" }.failure,
        )
    }

    // #20: upload progress must be observable in state while a file is attaching.
    @Test
    fun `upload progress is exposed while a file is attaching`() {
        api.socketKeys = mapOf("c-2" to "sk-2")
        repo.newConversation()
        await("upload conversation ready") {
            repo.state.value.activeConversationId == "c-2" && repo.state.value.sandboxStatus == "RUNNING"
        }
        api.uploadDelayMs = 1_500
        repo.send(
            "",
            listOf(OutgoingAttachment("catatan.txt", "text/plain", ByteArray(4_096), isImage = false)),
        )

        await("upload progress visible", 10_000) { repo.state.value.upload != null }
        val upload = repo.state.value.upload!!
        assertEquals("catatan.txt", upload.fileName)
        assertEquals(1, upload.fileIndex)
        assertEquals(1, upload.fileCount)

        await("file message sent", 25_000) {
            repo.state.value.messages.any { it.text == "Lampiran" && it.state == SendState.SENT }
        }
        assertNull("progress must clear when the upload ends", repo.state.value.upload)
    }

    // #20: cancelling during the attachment phase must fail the send cleanly.
    @Test
    fun `cancelling an upload fails the send without uploading`() {
        api.socketKeys = mapOf("c-2" to "sk-2")
        repo.newConversation()
        await("cancel conversation ready") {
            repo.state.value.activeConversationId == "c-2" && repo.state.value.sandboxStatus == "RUNNING"
        }
        api.workspaceDelayMs = 2_000
        repo.send(
            "",
            listOf(OutgoingAttachment("besar.bin", "application/octet-stream", ByteArray(2_048), isImage = false)),
        )

        await("send started", 5_000) { repo.state.value.sending }
        repo.cancelUpload()

        await("cancelled send failed", 20_000) {
            repo.state.value.messages.any { it.text == "Lampiran" && it.state == SendState.FAILED }
        }
        val failed = repo.state.value.messages.first { it.text == "Lampiran" && it.state == SendState.FAILED }
        assertTrue("failure must explain the cancel: ${failed.failure}", failed.failure.contains("dibatalkan"))
        assertEquals(0, api.calls.count { it.startsWith("POST /api/file/upload") })
        assertNull(repo.state.value.upload)
    }

    // #17: failed messages are editable and deletable at repository level.
    @Test
    fun `a failed message can be edited and deleted`() {
        api.failNextSend(500)
        repo.send("salah ketik")
        await("failed bubble") {
            repo.state.value.messages.any { it.text == "salah ketik" && it.state == SendState.FAILED }
        }
        val failed = repo.state.value.messages.first { it.text == "salah ketik" }

        assertTrue(repo.editFailedMessage(failed.id, "sudah benar"))
        await("edited message sent", 25_000) {
            repo.state.value.messages.any { it.text == "sudah benar" && it.state == SendState.SENT }
        }
        val sent = repo.state.value.messages.first { it.text == "sudah benar" && it.state == SendState.SENT }
        assertFalse("a delivered message is not deletable", repo.deleteMessage(sent.id))
        assertFalse("a delivered message is not editable", repo.editFailedMessage(sent.id, "ubah lagi"))

        api.failNextSend(500)
        repo.send("hapus aku")
        await("second failure") {
            repo.state.value.messages.any { it.text == "hapus aku" && it.state == SendState.FAILED }
        }
        val doomed = repo.state.value.messages.first { it.text == "hapus aku" }
        assertTrue(repo.deleteMessage(doomed.id))
        await("deleted locally") { repo.state.value.messages.none { it.text == "hapus aku" } }
    }

    // #12: a typed run phase, the humanised activity, step count and elapsed time.
    @Test
    fun `agent progress exposes a typed phase and elapsed time`() {
        api.thinkingTexts = listOf("Saya periksa dulu")
        api.activityTexts = listOf("ls -la")

        runBlocking { repo.syncNow() }

        await("run finished") { repo.state.value.agentProgress?.phase == AgentRunPhase.DONE }
        val progress = repo.state.value.agentProgress!!
        assertTrue("tool steps were not counted", progress.steps >= 1)
        assertEquals("Menjalankan perintah", progress.activity)
        assertTrue(progress.startedAtMs > 0)
        assertTrue(progress.updatedAtMs >= progress.startedAtMs)
        assertTrue(progress.elapsedMs >= 0)
    }

    /** A port nothing listens on: requests fail like a device with no network. */
    private fun closedPortUrl(): Pair<String, Int> {
        val probe = MockWebServer()
        probe.start()
        val port = probe.port
        val url = probe.url("/").toString()
        probe.shutdown()
        return url to port
    }

    private fun isoAt(epochSecond: Long): String =
        java.time.LocalDateTime.ofEpochSecond(epochSecond, 0, java.time.ZoneOffset.UTC).toString() + "Z"

    private fun durableFrame(eventId: String, text: String, epochSecond: Long, seq: Int): String =
        """{"type":"durable","seq":$seq,"event":{"id":"$eventId","kind":"MessageEvent",""" +
            """"source":"agent","timestamp":"${isoAt(epochSecond)}",""" +
            """"llm_message":{"role":"assistant","content":[{"type":"text","text":"$text"}]}}}"""

    private fun awaitSocketConnects(count: Int, timeoutMs: Long = 15_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && api.socketConnects.get() < count) {
            Thread.sleep(25)
        }
        assertTrue("socket did not connect", api.socketConnects.get() >= count)
    }

    private fun awaitMessages(repo: ConversationRepository, count: Int, timeoutMs: Long = 30_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && repo.state.value.messages.size < count) {
            Thread.sleep(25)
        }
        assertTrue(
            "only ${repo.state.value.messages.size} of $count socket messages arrived",
            repo.state.value.messages.size >= count,
        )
    }

    // B-4: the socket callback may not block, so a full buffer drops the frame and asks
    // REST to catch up. Capacity 1 makes the overflow deterministic without a long race.
    @Test
    fun `a bounded inbound buffer drops overflow and requests REST catch-up`() {
        val store = TokenStore(context, MemorySecretBox(), prefsName = "test.b4")
        val fresh = ConversationRepository(
            context = context,
            api = ApiClient(baseUrl = server.url("/").toString()),
            tokens = store,
            socket = SessionSocket(ApiClient.defaultClient(), ApiClient.defaultJson()),
            isAppForeground = { true },
            clock = System::currentTimeMillis,
            inboundCapacity = 1,
        )
        val frame = buildJsonObject { put("type", "durable") }
        assertTrue(fresh.enqueueInbound(ConversationRepository.Inbound("b4", frame)))
        val startedAt = System.nanoTime()
        assertFalse(fresh.enqueueInbound(ConversationRepository.Inbound("b4", frame)))
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        assertEquals(1, fresh.inboundDroppedCount)
        assertEquals(1, fresh.syncRequestCount)
        assertTrue("enqueue blocked for $elapsedMs ms", elapsedMs < 1_000)
    }

    private fun await(reason: String, timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(25)
        }
        val state = repo.state.value
        throw AssertionError(
            "timeout waiting for: $reason; active=${state.activeConversationId} " +
                "creating=${state.creating} phase=${state.phase} banner=${state.banner}",
        )
    }
}
