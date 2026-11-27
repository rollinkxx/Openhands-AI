package dev.rollink.chat.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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
}
