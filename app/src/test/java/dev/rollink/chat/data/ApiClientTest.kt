package dev.rollink.chat.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = ApiClient(baseUrl = server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun enqueue(code: Int, body: String) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    @Test
    fun `me sends bearer token and parses identity`() = runTest {
        enqueue(200, """{"id":"u-1","email":"a@b.c"}""")
        val result = api.me("secret-token")
        assertTrue(result is ApiResult.Ok)
        assertEquals("u-1", (result as ApiResult.Ok).value.id)

        val request = server.takeRequest()
        assertEquals("/api/v1/users/me", request.path)
        assertEquals("Bearer secret-token", request.getHeader("Authorization"))
    }

    @Test
    fun `401 maps to Unauthorized`() = runTest {
        enqueue(401, """{"detail":"bad token"}""")
        assertEquals(ApiResult.Unauthorized, api.me("bad"))
    }

    @Test
    fun `http error keeps the status code`() = runTest {
        enqueue(500, """{"detail":"boom"}""")
        val result = api.me("t")
        assertTrue(result is ApiResult.Http)
        assertEquals(500, (result as ApiResult.Http).code)
    }

    @Test
    fun `conversations batch get tolerates null entries`() = runTest {
        enqueue(
            200,
            """[null,{"id":"c-1","sandbox_id":"s-1","sandbox_status":"RUNNING",
               "conversation_url":"https://rt.example/api/conversations/c-1",
               "session_api_key":"sk"}]""",
        )
        val result = api.conversations("t", "c-1") as ApiResult.Ok
        assertEquals(1, result.value.filterNotNull().size)
        assertEquals("sk", result.value.filterNotNull().first().sessionApiKey)

        val request = server.takeRequest()
        assertEquals("/api/v1/app-conversations?ids=c-1", request.path)
    }

    @Test
    fun `rename sends a patch with only the title`() = runTest {
        enqueue(200, """{"id":"c-1","title":"Kopi pagi"}""")
        val result = api.updateConversationTitle("t", "c-1", "Kopi pagi")
        assertEquals("Kopi pagi", (result as ApiResult.Ok).value.title)

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/v1/app-conversations/c-1", request.path)
        assertEquals("""{"title":"Kopi pagi"}""", request.body.readUtf8())
    }

    @Test
    fun `send message posts the expected json`() = runTest {
        enqueue(200, """{"success":true,"sandbox_status":"RUNNING"}""")
        val result = api.sendMessage("t", "c-1", "halo agen")
        assertTrue((result as ApiResult.Ok).value.success)

        val request = server.takeRequest()
        assertEquals("/api/v1/app-conversations/c-1/send-message", request.path)
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"role\":\"user\""))
        assertTrue(body.contains("\"text\":\"halo agen\""))
        assertTrue(body.contains("\"run\":true"))
    }

    @Test
    fun `send message serializes an image part`() = runTest {
        enqueue(200, """{"success":true,"sandbox_status":"RUNNING"}""")
        val data = "data:image/png;base64,AAAA"
        val result = api.sendMessage(
            "t",
            "c-1",
            listOf(TextPart("lihat ini"), ImagePart(listOf(data))),
        )
        assertTrue((result as ApiResult.Ok).value.success)

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"type\":\"text\""))
        assertTrue(body.contains("\"type\":\"image\""))
        assertTrue(body.contains("\"image_urls\":[\"$data\"]"))
    }

    @Test
    fun `workspace sends the session key and parses the working dir`() = runTest {
        enqueue(200, """{"workspace":{"working_dir":"/workspace/project"}}""")
        val result = api.workspace(server.url("/api/conversations/c-1").toString(), "sk")
        assertEquals("/workspace/project", (result as ApiResult.Ok).value)

        val request = server.takeRequest()
        assertEquals("sk", request.getHeader("X-Session-API-Key"))
        assertEquals("/api/conversations/c-1", request.path)
    }

    @Test
    fun `upload posts a multipart file with the target path`() = runTest {
        enqueue(200, """{"success":true}""")
        val result = api.uploadFile(
            conversationUrl = server.url("/api/conversations/c-1").toString(),
            sessionKey = "sk",
            path = "/workspace/project/catatan.txt",
            fileName = "catatan.txt",
            mimeType = "text/plain",
            bytes = "halo".toByteArray(),
        )
        assertTrue(result is ApiResult.Ok)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("sk", request.getHeader("X-Session-API-Key"))
        assertTrue(request.path.orEmpty().startsWith("/api/file/upload?path="))
        val body = request.body.readUtf8()
        assertTrue(body.contains("filename=\"catatan.txt\""))
        assertTrue(body.contains("halo"))
    }

    @Test
    fun `agent session key is never sent over cleartext`() = runTest {
        val result = api.workspace("http://example.com/api/conversations/c-1", "sk")
        assertTrue(result is ApiResult.Network)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `409 and 410 are surfaced as http codes`() = runTest {
        enqueue(409, """{"detail":"sandbox paused"}""")
        assertEquals(409, (api.sendMessage("t", "c", "x") as ApiResult.Http).code)
        enqueue(410, """{"detail":"archived"}""")
        assertEquals(410, (api.sendMessage("t", "c", "x") as ApiResult.Http).code)
    }

    @Test
    fun `events query sends incremental cursor`() = runTest {
        enqueue(200, """{"items":[],"next_page_id":null}""")
        api.events("t", "c-1", sinceMs = 1_700_000_000_000)
        val request = server.takeRequest()
        val url = request.requestUrl!!
        assertEquals("/api/v1/conversation/c-1/events/search", url.encodedPath)
        // Regression: the server rejects TIMESTAMP_ASC with HTTP 422.
        assertEquals("TIMESTAMP", url.queryParameter("sort_order"))
        assertEquals("true", url.queryParameter("exclude_full_state"))
        assertEquals("2023-11-14T22:13:20Z", url.queryParameter("timestamp__gte"))
    }

    @Test
    fun `first load asks for the newest events`() = runTest {
        enqueue(200, """{"items":[],"next_page_id":null}""")
        api.events("t", "c-1", sinceMs = null)
        assertEquals("TIMESTAMP_DESC", server.takeRequest().requestUrl!!.queryParameter("sort_order"))
    }

    // B-9: revalidation and 429 handling on the events endpoint.
    @Test
    fun `events sends If-None-Match and treats 304 as no new events`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .addHeader("ETag", "\"v1\"")
                .setBody("""{"items":[],"next_page_id":null}"""),
        )
        server.enqueue(MockResponse().setResponseCode(304))
        assertTrue(api.events("t", "c-1", sinceMs = 1_700_000_000_000) is ApiResult.Ok)
        val second = api.events("t", "c-1", sinceMs = 1_700_000_000_000)
        assertTrue(second is ApiResult.Ok)
        assertTrue((second as ApiResult.Ok).value.items.isEmpty())
        assertNull(server.takeRequest().getHeader("If-None-Match"))
        assertEquals("\"v1\"", server.takeRequest().getHeader("If-None-Match"))
    }

    @Test
    fun `events waits for Retry-After then retries once`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "2"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"items":[],"next_page_id":null}"""))
        assertTrue(api.events("t", "c-1", sinceMs = 1_700_000_000_000) is ApiResult.Ok)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `events accepts an HTTP-date Retry-After`() = runTest {
        val at = java.time.Instant.now().plusSeconds(1)
            .atZone(java.time.ZoneOffset.UTC)
        val header = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(at)
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", header))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"items":[],"next_page_id":null}"""))
        assertTrue(api.events("t", "c-1", sinceMs = 1_700_000_000_000) is ApiResult.Ok)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `events stops after the retry cap and does not hang`() = runTest {
        repeat(5) { server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "0")) }
        val result = api.events("t", "c-1", sinceMs = 1_700_000_000_000)
        assertTrue(result is ApiResult.Http)
        assertEquals(429, (result as ApiResult.Http).code)
        assertEquals(3, server.requestCount)
    }

    // Cancellation must not be swallowed into ApiResult.Network: it has to reach the caller.
    @Test
    fun `events rethrows a cancellation from the http call instead of returning Network`() = runTest {
        val cancelling = ApiClient(
            baseUrl = server.url("/").toString(),
            client = OkHttpClient.Builder()
                .addInterceptor { throw CancellationException("cancelled") }
                .build(),
        )
        var result: ApiResult<EventPage>? = null
        val job = launch(Dispatchers.IO) {
            result = cancelling.events("t", "c-1", sinceMs = 1_700_000_000_000)
        }
        job.join()
        assertTrue("job must be cancelled, not completed with $result", job.isCancelled)
        assertNull(result)
    }

    // A long Retry-After must be interruptible: cancelling the job ends it at once.
    @Test
    fun `cancelling during a Retry-After wait stops the events job`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "30"))
        var result: ApiResult<EventPage>? = null
        val job = launch(Dispatchers.IO) {
            result = api.events("t", "c-1", sinceMs = 1_700_000_000_000)
        }
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline && server.requestCount < 1) Thread.sleep(10)
        assertEquals(1, server.requestCount)
        val startedAt = System.nanoTime()
        job.cancelAndJoin()
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        assertTrue(job.isCancelled)
        assertNull("cancellation must not produce a result", result)
        assertTrue("cancel took $elapsedMs ms", elapsedMs < 2_000)
        assertEquals("no retry after cancellation", 1, server.requestCount)
    }

    @Test
    fun `events keeps 401 as Unauthorized and does not retry`() = runTest {
        enqueue(401, """{"detail":"expired"}""")
        assertEquals(ApiResult.Unauthorized, api.events("t", "c-1", sinceMs = 1_700_000_000_000))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `events maps a malformed body to Decode`() = runTest {
        enqueue(200, """{"items":""")
        assertTrue(api.events("t", "c-1", sinceMs = 1_700_000_000_000) is ApiResult.Decode)
    }

    @Test
    fun `events maps an unreachable host to Network`() = runTest {
        val dead = ApiClient(baseUrl = "http://127.0.0.1:1/")
        assertTrue(dead.events("t", "c-1", sinceMs = 1_700_000_000_000) is ApiResult.Network)
    }

    @Test
    fun `retry-after parser clamps seconds, dates, and garbage`() {
        assertEquals(5_000L, ApiClient.retryAfterDelayMs("5", 0L))
        assertEquals(30_000L, ApiClient.retryAfterDelayMs("3600", 0L))
        assertEquals(0L, ApiClient.retryAfterDelayMs("-10", 0L))
        assertEquals(1_000L, ApiClient.retryAfterDelayMs(null, 0L))
        assertEquals(1_000L, ApiClient.retryAfterDelayMs("not-a-date", 0L))
        val now = java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()
        assertEquals(5_000L, ApiClient.retryAfterDelayMs("Thu, 01 Jan 2026 00:00:05 GMT", now))
    }

    @Test
    fun `base url with sub path is preserved`() = runTest {
        val nested = ApiClient(baseUrl = server.url("/tenant/api/").toString())
        enqueue(200, """{"id":"u"}""")
        nested.me("t")
        assertEquals("/tenant/api/api/v1/users/me", server.takeRequest().path)
    }

    @Test
    fun `malformed body maps to Decode failure`() = runTest {
        enqueue(200, """{"id":""")
        assertTrue(api.me("t") is ApiResult.Decode)
    }

    @Test
    fun `interrupt posts to the agent conversation with the session key`() = runTest {
        enqueue(200, """{}""")
        val result = api.interruptConversation(server.url("/api/conversations/c-1/").toString(), "sk")
        assertTrue(result is ApiResult.Ok)

        val request = server.takeRequest()
        assertEquals("/api/conversations/c-1/interrupt", request.path)
        assertEquals("POST", request.method)
        assertEquals("sk", request.getHeader("X-Session-API-Key"))
        assertEquals(null, request.getHeader("Authorization"))
    }

    @Test
    fun `run posts to the agent conversation after an interrupt`() = runTest {
        enqueue(200, """{}""")
        api.runConversation(server.url("/api/conversations/c-1").toString(), "sk")
        assertEquals("/api/conversations/c-1/run", server.takeRequest().path)
    }

    @Test
    fun `a blank session key never reaches the network`() = runTest {
        val result = api.interruptConversation(server.url("/api/conversations/c-1").toString(), "")
        assertEquals(401, (result as ApiResult.Http).code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a cleartext agent URL is rejected before the key leaves the app`() = runTest {
        val result = api.interruptConversation("http://example.com/api/conversations/c-1", "sk")
        assertTrue(result is ApiResult.Network)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `resume sandbox posts to the sandbox endpoint`() = runTest {
        enqueue(200, """{}""")
        api.resumeSandbox("t", "s-1")
        val request = server.takeRequest()
        assertEquals("/api/v1/sandboxes/s-1/resume", request.path)
        assertEquals("Bearer t", request.getHeader("Authorization"))
    }

    @Test
    fun `a 429 response exposes rate limit headers`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(429)
                .addHeader("Retry-After", "3")
                .addHeader("X-RateLimit-Remaining", "0")
                .addHeader("X-RateLimit-Reset", "1700000000")
                .addHeader("X-RateLimit-Limit", "100")
                .setBody("""{"detail":"slow down"}"""),
        )

        val result = api.me("t") as ApiResult.Http

        assertEquals(429, result.code)
        assertEquals("3", result.retryAfter)
        assertEquals(0, result.rateLimitRemaining)
        assertEquals(100, result.rateLimitLimit)
        assertEquals(1_700_000_000_000L, result.rateLimitResetMs)
    }

    @Test
    fun `send message carries an idempotency key when supplied`() = runTest {
        enqueue(200, """{"success":true}""")

        api.sendMessage("t", "c-1", listOf(TextPart("halo")), idempotencyKey = "client-42")

        assertEquals("client-42", server.takeRequest().getHeader("Idempotency-Key"))
    }

    @Test
    fun `upload reports how many bytes left the device`() = runTest {
        enqueue(200, """{}""")
        val progress = mutableListOf<Long>()

        val result = api.uploadFile(
            conversationUrl = server.url("/api/conversations/c-1").toString(),
            sessionKey = "sk",
            path = "/workspace/a.bin",
            fileName = "a.bin",
            mimeType = "application/octet-stream",
            bytes = ByteArray(20_000),
            onProgress = { sent, _ -> progress += sent },
        )

        assertTrue(result is ApiResult.Ok)
        assertEquals(20_000L, progress.last())
        assertEquals("sk", server.takeRequest().getHeader("X-Session-API-Key"))
    }

    @Test
    fun `conversation search sends the pulse cursor and sort order`() = runTest {
        enqueue(200, """{"items":[],"next_page_id":null}""")

        api.searchConversations(
            token = "t",
            limit = 100,
            updatedAtGte = 1_700_000_000_000,
            sortOrder = "UPDATED_AT_DESC",
        )

        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/v1/app-conversations/search", url.encodedPath)
        assertEquals("100", url.queryParameter("limit"))
        assertEquals("2023-11-14T22:13:20Z", url.queryParameter("updated_at__gte"))
        assertEquals("UPDATED_AT_DESC", url.queryParameter("sort_order"))
    }

    @Test
    fun `last messages asks only for the newest message events`() = runTest {
        enqueue(200, """{"items":[],"next_page_id":null}""")

        api.lastMessages("t", "c-1", limit = 5)

        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/v1/conversation/c-1/events/search", url.encodedPath)
        assertEquals("5", url.queryParameter("limit"))
        assertEquals("TIMESTAMP_DESC", url.queryParameter("sort_order"))
        assertEquals("MessageEvent", url.queryParameter("kind__eq"))
        assertEquals("true", url.queryParameter("exclude_full_state"))
    }
}
