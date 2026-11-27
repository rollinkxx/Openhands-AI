package dev.rollink.chat.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Agent-server events can carry image URLs that only make sense inside the sandbox:
 * relative paths, or `localhost` URLs from the tool that produced the screenshot.
 * The phone can only reach the conversation host, so rewrite those before Coil sees them.
 */
data class ImageAuth(val baseUrl: String = "", val sessionKey: String = "")

object ImageUrls {
    private val LOCAL_HOSTS = setOf(
        "localhost",
        "127.0.0.1",
        "0.0.0.0",
        "host.docker.internal",
        "10.0.2.2",
    )

    private fun isSelfContained(url: String): Boolean =
        url.startsWith("data:") || url.startsWith("content:") || url.startsWith("file:")

    fun resolve(raw: String, conversationUrl: String?): String {
        val url = raw.trim()
        if (url.isEmpty() || isSelfContained(url)) return url
        val base = conversationUrl?.toHttpUrlOrNull() ?: return url
        return when {
            url.startsWith("//") -> "${base.scheme}:$url"
            url.startsWith("/") -> base.resolve(url)?.toString() ?: url
            else -> {
                val absolute = url.toHttpUrlOrNull()
                when {
                    absolute == null -> base.resolve(url)?.toString() ?: url
                    absolute.host !in LOCAL_HOSTS -> url
                    else -> absolute.newBuilder()
                        .scheme(base.scheme)
                        .host(base.host)
                        .port(base.port)
                        .build()
                        .toString()
                }
            }
        }
    }

    /**
     * Returns a URL that Coil can hand to OkHttp, or null when the host is malformed.
     * OkHttp re-validates the host when it creates an Address, and an async call that fails
     * there throws on its dispatcher thread, which would otherwise kill the process.
     */
    fun resolveOrNull(raw: String, conversationUrl: String?): String? {
        val resolved = resolve(raw, conversationUrl)
        if (resolved.isEmpty()) return null
        if (isSelfContained(resolved)) return resolved
        val parsed = resolved.toHttpUrlOrNull() ?: return null
        return runCatching {
            parsed.newBuilder()
                .scheme(parsed.scheme)
                .host(parsed.host)
                .port(parsed.port)
                .build()
        }.getOrNull()?.toString()
    }

    /** The session key is only sent to the conversation host, never to a third-party image host. */
    fun sessionKeyFor(url: String, conversationUrl: String?, sessionKey: String?): String? {
        if (sessionKey.isNullOrBlank() || conversationUrl.isNullOrBlank()) return null
        val target = url.toHttpUrlOrNull() ?: return null
        val base = conversationUrl.toHttpUrlOrNull() ?: return null
        return sessionKey.takeIf { target.host == base.host && target.port == base.port }
    }
}
