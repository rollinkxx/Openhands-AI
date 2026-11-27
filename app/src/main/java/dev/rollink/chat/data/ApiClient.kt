package dev.rollink.chat.data

import dev.rollink.chat.util.HttpDispatchers
import dev.rollink.chat.util.Logx
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Suppress("TooManyFunctions")
class ApiClient(
    baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = defaultJson(),
) {
    private val base: HttpUrl = baseUrl.toHttpUrl()

    suspend fun me(token: String): ApiResult<UserMe> =
        request(get("/api/v1/users/me", token)) { json.decodeFromString<UserMe>(it) }

    suspend fun conversations(token: String, conversationId: String): ApiResult<List<AppConversation?>> =
        request(get("/api/v1/app-conversations", token, "ids" to conversationId)) {
            json.decodeFromString<List<AppConversation?>>(it)
        }

    suspend fun startConversation(token: String, body: StartConversationRequest): ApiResult<StartTask> =
        request(post("/api/v1/app-conversations", token, json.encodeToString(body))) {
            json.decodeFromString<StartTask>(it)
        }

    suspend fun settings(token: String): ApiResult<UserSettings> = request(
        get("/api/v1/settings", token),
    ) { json.decodeFromString<UserSettings>(it) }

    /** Partial payload: the server deep-merges, so other settings stay untouched. */
    suspend fun setMemoryEnabled(token: String, enabled: Boolean): ApiResult<Unit> = request(
        post("/api/v1/settings", token, """{"enable_memory_context":$enabled}"""),
    ) { }

    /** Every conversation the account already owns, newest first. */
    suspend fun searchConversations(
        token: String,
        limit: Int = 50,
        pageId: String? = null,
    ): ApiResult<AppConversationPage> {
        val params = buildList {
            add("limit" to limit.toString())
            if (pageId != null) add("page_id" to pageId)
        }
        return request(
            get("/api/v1/app-conversations/search", token, *params.toTypedArray()),
        ) { json.decodeFromString<AppConversationPage>(it) }
    }

    suspend fun deleteConversation(token: String, conversationId: String): ApiResult<Unit> =
        request(delete("/api/v1/app-conversations/$conversationId", token)) { }

    suspend fun startTask(token: String, taskId: String): ApiResult<List<StartTask?>> =
        request(get("/api/v1/app-conversations/start-tasks", token, "ids" to taskId)) {
            json.decodeFromString<List<StartTask?>>(it)
        }

    suspend fun sendMessage(token: String, conversationId: String, text: String): ApiResult<SendMessageResponse> =
        sendMessage(token, conversationId, listOf(TextPart(text)))

    suspend fun sendMessage(
        token: String,
        conversationId: String,
        content: List<ContentPart>,
    ): ApiResult<SendMessageResponse> {
        val body = SendMessageRequest(content = content)
        return request(
            post(
                "/api/v1/app-conversations/$conversationId/send-message",
                token,
                json.encodeToString(body),
            ),
        ) { json.decodeFromString<SendMessageResponse>(it) }
    }

    /** Workspace directory the agent uses for uploaded files. */
    suspend fun workspace(conversationUrl: String, sessionKey: String): ApiResult<String> {
        val target = agentUrl(conversationUrl, "") ?: return invalidAgentUrl()
        if (!isSecureAgentUrl(target)) return insecureAgentUrl()
        return request(
            {
                execute(
                    Request.Builder()
                        .url(target)
                        .header("X-Session-API-Key", sessionKey)
                        .get()
                        .build(),
                )
            },
        ) { body ->
            val root = json.parseToJsonElement(body).jsonObject
            root["workspace"]?.jsonObject?.get("working_dir")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
                ?: error("Workspace percakapan tidak tersedia")
        }
    }

    /** Upload one attachment to the sandbox; the agent can then read it by path. */
    suspend fun uploadFile(
        conversationUrl: String,
        sessionKey: String,
        path: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): ApiResult<Unit> {
        val trimmed = conversationUrl.trimEnd('/')
        val marker = trimmed.indexOf("/api/conversations")
        if (marker <= 0) return invalidAgentUrl()
        val target = runCatching {
            (trimmed.substring(0, marker) + "/api/file/upload").toHttpUrl().newBuilder()
                .addQueryParameter("path", path)
                .build()
        }.getOrNull() ?: return invalidAgentUrl()
        if (!isSecureAgentUrl(target)) return insecureAgentUrl()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        return request(
            {
                execute(
                    Request.Builder()
                        .url(target)
                        .header("X-Session-API-Key", sessionKey)
                        .post(body)
                        .build(),
                )
            },
        ) { }
    }

    suspend fun events(
        token: String,
        conversationId: String,
        sinceMs: Long?,
        limit: Int = 60,
        pageId: String? = null,
    ): ApiResult<EventPage> {
        val params = buildList {
            add("limit" to limit.toString())
            // First load wants the newest page; incremental syncs walk forward from the cursor.
            add("sort_order" to if (sinceMs == null) "TIMESTAMP_DESC" else "TIMESTAMP")
            add("exclude_full_state" to "true")
            if (sinceMs != null && sinceMs > 0) add("timestamp__gte" to isoSeconds(sinceMs))
            if (pageId != null) add("page_id" to pageId)
        }
        return request(get("/api/v1/conversation/$conversationId/events/search", token, *params.toTypedArray())) {
            json.decodeFromString<EventPage>(it)
        }
    }

    suspend fun sandboxes(token: String, sandboxId: String): ApiResult<List<Sandbox?>> =
        request(get("/api/v1/sandboxes", token, "id" to sandboxId)) {
            json.decodeFromString<List<Sandbox?>>(it)
        }

    suspend fun resumeSandbox(token: String, sandboxId: String): ApiResult<Unit> =
        request(post("/api/v1/sandboxes/$sandboxId/resume", token, "{}")) { }

    /**
     * Interrupt the agent's current run on its own agent server. This is deliberately not
     * the sandbox pause endpoint: the cloud sandbox keeps running and can resume the same
     * session with [runConversation].
     */
    suspend fun interruptConversation(conversationUrl: String, sessionKey: String): ApiResult<Unit> =
        agentPost(conversationUrl, "interrupt", sessionKey)

    /** Resume the agent run after an interrupt. */
    suspend fun runConversation(conversationUrl: String, sessionKey: String): ApiResult<Unit> =
        agentPost(conversationUrl, "run", sessionKey)

    private suspend fun agentPost(conversationUrl: String, action: String, sessionKey: String): ApiResult<Unit> {
        if (sessionKey.isBlank()) return ApiResult.Http(401, "Sesi agen tidak tersedia.")
        val target = agentUrl(conversationUrl, action) ?: return invalidAgentUrl()
        if (!isSecureAgentUrl(target)) return insecureAgentUrl()
        return request(
            {
                execute(
                    Request.Builder()
                        .url(target)
                        .header("X-Session-API-Key", sessionKey)
                        .post("{}".toRequestBody(JSON_MEDIA))
                        .build(),
                )
            },
        ) { }
    }

    private suspend fun <T> request(call: suspend () -> ApiResult<String>, decode: (String) -> T): ApiResult<T> =
        when (val raw = call()) {
            is ApiResult.Ok -> try {
                ApiResult.Ok(decode(raw.value))
            } catch (t: Throwable) {
                ApiResult.Decode(t)
            }
            is ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Http -> raw
            is ApiResult.Network -> raw
            is ApiResult.Decode -> raw
        }

    private fun get(path: String, token: String, vararg query: Pair<String, String>): suspend () -> ApiResult<String> =
        {
            execute(Request.Builder().url(url(path, query)).auth(token).get().build())
        }

    private fun delete(path: String, token: String): suspend () -> ApiResult<String> = {
        execute(Request.Builder().url(url(path)).auth(token).delete().build())
    }

    private fun post(path: String, token: String, body: String): suspend () -> ApiResult<String> = {
        execute(
            Request.Builder()
                .url(url(path))
                .auth(token)
                .post(body.toRequestBody(JSON_MEDIA))
                .build(),
        )
    }

    private fun url(path: String, query: Array<out Pair<String, String>> = emptyArray()): HttpUrl {
        val builder = base.newBuilder()
        path.trim('/').split('/').filter { it.isNotEmpty() }.forEach(builder::addPathSegment)
        query.forEach { (name, value) -> builder.addQueryParameter(name, value) }
        return builder.build()
    }

    private fun Request.Builder.auth(token: String): Request.Builder = header("Authorization", "Bearer $token")

    private suspend fun execute(request: Request): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.code == 401 -> {
                        Logx.w("Api", "ditolak", "method" to request.method, "path" to request.url.encodedPath)
                        ApiResult.Unauthorized
                    }
                    response.isSuccessful -> ApiResult.Ok(body)
                    else -> {
                        Logx.w(
                            "Api",
                            "status tidak sukses",
                            "method" to request.method,
                            "path" to request.url.encodedPath,
                            "status" to response.code,
                        )
                        ApiResult.Http(response.code, body.take(400))
                    }
                }
            }
        } catch (t: Throwable) {
            Logx.e("Api", "gagal menghubungi server", t, "method" to request.method, "path" to request.url.encodedPath)
            ApiResult.Network(t)
        }
    }

    private fun agentUrl(conversationUrl: String, action: String): HttpUrl? = runCatching {
        val suffix = if (action.isBlank()) "" else "/$action"
        (conversationUrl.trimEnd('/') + suffix).toHttpUrl()
    }.getOrNull()

    // The session key is a bearer credential: never send it over cleartext.
    private fun isSecureAgentUrl(url: HttpUrl): Boolean =
        url.isHttps || url.host == "localhost" || url.host == "127.0.0.1"

    private fun invalidAgentUrl(): ApiResult<Nothing> =
        ApiResult.Network(IllegalArgumentException("URL agen tidak valid"))

    private fun insecureAgentUrl(): ApiResult<Nothing> =
        ApiResult.Network(IllegalArgumentException("URL agen harus HTTPS"))

    private fun isoSeconds(epochMs: Long): String =
        java.time.Instant.ofEpochMilli(epochMs).truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()

    companion object {
        const val DEFAULT_BASE_URL = "https://app.all-hands.dev/"

        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
            isLenient = true
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .dispatcher(HttpDispatchers.logging("api-http"))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
