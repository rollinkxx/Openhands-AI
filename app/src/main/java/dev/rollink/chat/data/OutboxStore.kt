package dev.rollink.chat.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * A message accepted from the user but not yet confirmed by the server. Only text is
 * persisted: attachment bytes stay in memory (see [ConversationRepository]) and are never
 * written to disk, so an entry that had attachments cannot be replayed after a restart.
 */
@Serializable
data class OutboxEntry(
    val clientId: String,
    val conversationId: String,
    val text: String,
    val createdAt: Long,
    val attempts: Int = 0,
    /** Epoch millis before which the outbox must not retry; 0 means now. */
    val nextAttemptAt: Long = 0,
    val lastError: String = "",
    /** True when the original message carried attachments that are no longer available. */
    val hadAttachments: Boolean = false,
    /** True when the failure is final and the outbox must not retry it automatically. */
    val terminal: Boolean = false,
)

/**
 * Durable outbox, one JSONL file per account. It holds no token or session key, and it is
 * removed on logout together with the transcripts.
 */
class OutboxStore(
    context: Context,
    private val profileKey: String,
) {
    @Serializable
    private data class Header(val v: Int = 1, val profileKey: String)

    private val json = ApiClient.defaultJson()
    private val dir = File(context.applicationContext.filesDir, "outbox")
    private val file = File(dir, "${safeName(profileKey)}.jsonl")
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, OutboxEntry>()
    private var loaded = false

    suspend fun load(): List<OutboxEntry> = mutex.withLock {
        ensureLoaded()
        entries.values.sortedBy { it.createdAt }
    }

    suspend fun upsert(entry: OutboxEntry) = mutex.withLock {
        ensureLoaded()
        entries[entry.clientId] = entry
        rewrite()
    }

    suspend fun remove(clientId: String) = mutex.withLock {
        ensureLoaded()
        if (entries.remove(clientId) != null) rewrite()
    }

    /** Moves pending sends to the server-assigned id when the local one is adopted. */
    suspend fun reassign(oldConversationId: String, newConversationId: String) = mutex.withLock {
        ensureLoaded()
        var changed = false
        entries.values.forEach { entry ->
            if (entry.conversationId == oldConversationId) {
                entries[entry.clientId] = entry.copy(conversationId = newConversationId)
                changed = true
            }
        }
        if (changed) rewrite()
    }

    suspend fun clear() = mutex.withLock {
        entries.clear()
        loaded = true
        withContext(Dispatchers.IO) { file.delete() }
    }

    suspend fun count(): Int = mutex.withLock {
        ensureLoaded()
        entries.size
    }

    private fun ensureLoaded() {
        if (loaded) return
        if (!file.exists()) {
            loaded = true
            return
        }
        val lines = runCatching { file.readLines() }.getOrNull() ?: return
        loaded = true
        val header = lines.firstOrNull { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<Header>(it) }.getOrNull() }
        if (header == null || header.profileKey != profileKey) {
            entries.clear()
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
            val entry = runCatching { json.decodeFromString<OutboxEntry>(line) }.getOrNull()
                ?: return@forEach
            entries[entry.clientId] = entry
        }
    }

    private suspend fun rewrite() = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val body = entries.values.joinToString("") { json.encodeToString(it) + "\n" }
        file.writeText(json.encodeToString(Header(profileKey = profileKey)) + "\n" + body)
    }

    private fun safeName(key: String): String = key.replace(UNSAFE_KEY, "_").take(MAX_KEY_LENGTH).ifBlank { "default" }

    private companion object {
        const val MAX_KEY_LENGTH = 80
        val UNSAFE_KEY = Regex("[^A-Za-z0-9._-]")
    }
}
