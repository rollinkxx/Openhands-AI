package dev.rollink.chat.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * Maps agent-server events (identical shape over REST and WebSocket) to what the
 * chat needs. Unknown kinds are ignored on purpose: the envelope may grow.
 */
object EventMapper {

    sealed interface Mapped {
        data class Message(
            val id: String,
            val text: String,
            val mine: Boolean,
            val timestampMs: Long,
        ) : Mapped

        data class Activity(
            val id: String,
            val label: String,
            val timestampMs: Long,
        ) : Mapped

        data class Status(val label: String?) : Mapped

        data object Ignored : Mapped
    }

    fun map(event: JsonObject, fallbackTs: Long = System.currentTimeMillis()): Mapped {
        val kind = event.str("kind") ?: return Mapped.Ignored
        val id = event.str("id") ?: return Mapped.Ignored
        val timestamp = event.str("timestamp")?.let(::parseTimestamp) ?: fallbackTs
        return when (kind) {
            "MessageEvent" -> {
                val text = messageText(event)
                if (text.isBlank()) {
                    Mapped.Ignored
                } else {
                    // The socket and the REST catch-up can carry the same message under two
                    // event ids. The message's own id, when present, is the stable identity.
                    val messageId = (event["llm_message"] as? JsonObject)
                        ?.str("id")
                        ?.takeIf { it.isNotBlank() }
                        ?: id
                    Mapped.Message(messageId, text, event.str("source") == "user", timestamp)
                }
            }
            "ActionEvent" -> Mapped.Activity(
                id = id,
                label = event.str("summary")?.takeIf { it.isNotBlank() }
                    ?: event.str("tool_name")?.takeIf { it.isNotBlank() }
                    ?: "aksi",
                timestampMs = timestamp,
            )
            "ConversationStateUpdateEvent" -> {
                val key = event.str("key")
                Mapped.Status(event.str("value").takeIf { key == "execution_status" || key == null })
            }
            else -> Mapped.Ignored
        }
    }

    fun messageText(event: JsonObject): String {
        val llm = event["llm_message"] as? JsonObject
        val parts = llm?.get("content") as? JsonArray
        val joined = parts?.joinToString("") { part ->
            val obj = part as? JsonObject ?: return@joinToString ""
            val type = obj.str("type")
            if (type == "text" || type == null) obj.str("text").orEmpty() else ""
        }.orEmpty()
        return joined.ifBlank { event.str("message").orEmpty() }.trim()
    }

    /**
     * The agent server emits naive timestamps ("2026-11-25T00:13:39.574851") that are UTC.
     * Instant.parse rejects them, and falling back to the device clock poisons the sync
     * cursor, so parse the three shapes explicitly.
     */
    fun parseTimestamp(raw: String): Long? {
        val text = raw.trim().replace(' ', 'T')
        if (text.isEmpty()) return null
        runCatching { return Instant.parse(text).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli() }
        return null
    }

    private fun JsonObject.str(key: String): String? = runCatching {
        (this[key] as? JsonPrimitive)?.contentOrNull
    }.getOrNull()
}
