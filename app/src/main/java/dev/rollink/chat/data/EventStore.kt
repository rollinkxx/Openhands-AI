package dev.rollink.chat.data

import android.content.Context
import dev.rollink.chat.domain.ChatMessage
import dev.rollink.chat.domain.EchoRules
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * Append-only JSONL log per conversation. Later lines with the same id override
 * earlier ones, which lets delivery state changes be appended instead of rewriting.
 */
class EventStore(context: Context, private val conversationId: String) {

    /** First line of every store file: proof that the rows below belong to this conversation. */
    @Serializable
    private data class Header(val v: Int = 2, val conversationId: String)

    private val json = ApiClient.defaultJson()
    private val dir = File(context.applicationContext.filesDir, "chat")
    private val file = File(dir, "$conversationId.jsonl")
    private val mutex = Mutex()
    private val ordered = LinkedHashMap<String, ChatMessage>()
    private var loaded = false
    private var lastTimestamp = 0L

    suspend fun load(limit: Int = 1500): List<ChatMessage> = mutex.withLock {
        ensureLoaded()
        dropEchoedOptimistic()
        // Insertion order is not chronological once history arrives page by page
        // (newest page first), so the store always hands back a time-ordered list.
        // sortedBy is stable: equal timestamps keep their arrival order.
        ordered.values.sortedBy { it.timestampMs }.takeLast(limit)
    }

    suspend fun upsert(message: ChatMessage): Boolean = mutex.withLock {
        ensureLoaded()
        val isNew = !ordered.containsKey(message.id)
        ordered[message.id] = message
        if (message.timestampMs > lastTimestamp) lastTimestamp = message.timestampMs
        appendLine(message)
        if (ordered.size > MAX_STORED) compact()
        isNew
    }

    suspend fun remove(id: String): Boolean = mutex.withLock {
        ensureLoaded()
        val removed = ordered.remove(id) != null
        if (removed) rewrite()
        removed
    }

    suspend fun clear() = mutex.withLock {
        ensureLoaded()
        ordered.clear()
        lastTimestamp = 0
        withContext(Dispatchers.IO) { file.delete() }
    }

    suspend fun count(): Int = mutex.withLock {
        ensureLoaded()
        // Count what the screen can actually show. A stale optimistic row is dropped by
        // load(), so counting it here would keep "more history" true forever.
        dropEchoedOptimistic()
        ordered.size
    }

    suspend fun newestTimestamp(): Long = mutex.withLock {
        ensureLoaded()
        lastTimestamp
    }

    /**
     * A delivered optimistic row and the server row for the same message both live here after
     * a send whose echo was recognised late. Only the server row may survive, otherwise the
     * next open shows the same message twice.
     */
    private suspend fun dropEchoedOptimistic() {
        val snapshot = ordered.values.toList()
        val stale = EchoRules.staleLocalCopies(snapshot)
        if (stale.isEmpty()) return
        stale.forEach { ordered.remove(it.id) }
        rewrite()
    }

    private fun ensureLoaded() {
        if (loaded) return
        if (!file.exists()) {
            loaded = true
            return
        }
        // An unreadable file must not count as "loaded": the store would look empty and the
        // next append would write a second history next to the rows it failed to read.
        val lines = runCatching { file.readLines() }.getOrNull() ?: return
        loaded = true
        val header = lines.firstOrNull { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<Header>(it) }.getOrNull() }
        // Rows without a matching header are either an old format or events leaked from
        // another conversation by a switch: either way they cannot be trusted, so start
        // clean and let the caller reload the real history from the server.
        if (header == null || header.conversationId != conversationId) {
            ordered.clear()
            lastTimestamp = 0
            file.delete()
            return
        }
        var first = true
        lines.forEach { line ->
            if (line.isBlank()) return@forEach
            if (first) {
                first = false
                return@forEach
            }
            val message = runCatching { json.decodeFromString<ChatMessage>(line) }.getOrNull()
                ?: return@forEach
            ordered[message.id] = message
            if (message.timestampMs > lastTimestamp) lastTimestamp = message.timestampMs
        }
    }

    private suspend fun appendLine(message: ChatMessage) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        if (!file.exists() || file.length() == 0L) file.appendText(headerLine())
        file.appendText(json.encodeToString(message) + "\n")
    }

    private fun headerLine(): String = json.encodeToString(Header(conversationId = conversationId)) + "\n"

    private suspend fun rewrite() = withContext(Dispatchers.IO) {
        dir.mkdirs()
        file.writeText(headerLine() + ordered.values.joinToString("") { json.encodeToString(it) + "\n" })
    }

    private suspend fun compact() = withContext(Dispatchers.IO) {
        // Insertion order is arrival order, and a history backfill arrives newest page first,
        // so keeping the tail of the map would delete the newest messages and leave the
        // oldest ones behind the sync cursor. The transcript is ordered by time instead.
        val keep = ordered.values.sortedBy { it.timestampMs }.takeLast(MAX_STORED / 2)
        ordered.clear()
        keep.forEach { ordered[it.id] = it }
        dir.mkdirs()
        file.writeText(headerLine() + keep.joinToString("") { json.encodeToString(it) + "\n" })
    }

    private companion object {
        const val MAX_STORED = 4000
    }
}
