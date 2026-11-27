package dev.rollink.chat.data

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * One WebSocket run against /sockets/session/{conversation_id}. Credentials are sent
 * in the first frame, never in the URL, so they cannot leak through proxy logs.
 */
class SessionSocket(private val client: OkHttpClient, private val json: Json) {

    suspend fun run(
        url: String,
        sessionKey: String,
        onConnected: () -> Unit = {},
        onFrame: (JsonObject) -> Unit,
    ): Int = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).build()
        val socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(
                        json.encodeToString(
                            JsonObject.serializer(),
                            buildJsonObject {
                                put("type", "auth")
                                put("session_api_key", sessionKey)
                            },
                        ),
                    )
                    onConnected()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val frame = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                    if (frame != null) onFrame(frame)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    // Complete the closing handshake so onClosed fires and the reconnect
                    // loop is not left waiting on a half-closed socket.
                    webSocket.close(NORMAL_CLOSURE, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (continuation.isActive) continuation.resumeWith(Result.success(code))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (continuation.isActive) {
                        continuation.resumeWith(Result.success(response?.code?.let { -it } ?: -1))
                    }
                }
            },
        )
        continuation.invokeOnCancellation { socket.close(1000, "client cancelled") }
    }

    companion object {
        private const val NORMAL_CLOSURE = 1000

        /**
         * conversation_url looks like https://host[/prefix]/api/conversations/{id}.
         * The socket lives at the same prefix: https://host[/prefix]/sockets/session/{id}.
         */
        fun socketUrl(conversationUrl: String, conversationId: String, afterSeq: Long?): String? {
            val base = conversationUrl.toHttpUrlOrNull() ?: return null
            val segments = base.pathSegments
            val marker = segments.lastIndexOf("conversations")
            if (marker < 0) return null
            // Agent server mounts HTTP routes under /api and sockets at the root.
            val prefix = segments.take(marker).let { if (it.lastOrNull() == "api") it.dropLast(1) else it }
            val builder = base.newBuilder()
                .query(null)
                .fragment(null)
                .encodedPath("/")
            (prefix + listOf("sockets", "session", conversationId)).forEach(builder::addPathSegment)
            if (afterSeq != null && afterSeq > 0) {
                builder.addQueryParameter("after_seq", afterSeq.toString())
            }
            return builder.build().toString()
        }
    }
}
