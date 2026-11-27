package dev.rollink.chat.data

import dev.rollink.chat.domain.AgentTask
import dev.rollink.chat.domain.AgentTaskStatus
import dev.rollink.chat.util.Redact
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Maps agent-server events (identical shape over REST and WebSocket) to what the
 * chat needs. Unknown kinds are ignored on purpose: the envelope may grow.
 */
private val MARKDOWN_IMAGE = Regex("""!\[[^\]]*]\(\s*<?([^)\s>]+)>?\s*\)""")

object EventMapper {

    private const val ACTIVITY_DETAIL_MAX = 160

    sealed interface Mapped {
        data class Message(
            val id: String,
            val text: String,
            val mine: Boolean,
            val timestampMs: Long,
            val images: List<String> = emptyList(),
            /** Reasoning carried by the same event as the answer; emitted separately. */
            val reasoning: String = "",
        ) : Mapped

        data class Activity(
            val id: String,
            val label: String,
            val detail: String,
            val timestampMs: Long,
        ) : Mapped

        /** The agent's own reasoning ("Thinking"), rendered as a collapsible block. */
        data class Thinking(val id: String, val text: String, val timestampMs: Long) : Mapped

        /** Latest task_tracker plan; the repository keeps the newest snapshot per conversation. */
        data class TaskList(
            val id: String,
            val tasks: List<AgentTask>,
            val timestampMs: Long,
        ) : Mapped

        data class Status(
            val label: String?,
            val contextWindow: Int? = null,
            val perTurnToken: Int? = null,
        ) : Mapped

        data object Ignored : Mapped
    }

    fun map(event: JsonObject, fallbackTs: Long = System.currentTimeMillis()): Mapped {
        val kind = event.str("kind") ?: return Mapped.Ignored
        val id = event.str("id") ?: return Mapped.Ignored
        val timestamp = event.str("timestamp")?.let(::parseTimestamp) ?: fallbackTs
        return when (kind) {
            "MessageEvent" -> {
                val text = contentText(event)
                val images = imageUrls(event)
                val reasoning = reasoningText(event)
                when {
                    text.isNotBlank() || images.isNotEmpty() -> {
                        // The socket and the REST catch-up can carry the same message under
                        // two event ids. The message's own id is the stable identity.
                        val messageId = (event["llm_message"] as? JsonObject)
                            ?.str("id")
                            ?.takeIf { it.isNotBlank() }
                            ?: id
                        Mapped.Message(
                            messageId,
                            text,
                            event.str("source") == "user",
                            timestamp,
                            images,
                            reasoning = reasoning,
                        )
                    }
                    reasoning.isNotBlank() -> Mapped.Thinking(id, reasoning, timestamp)
                    else -> {
                        // Older payloads carry the text only in the top-level field.
                        val fallback = event.str("message").orEmpty().trim()
                        if (fallback.isEmpty()) {
                            Mapped.Ignored
                        } else {
                            Mapped.Message(id, fallback, event.str("source") == "user", timestamp)
                        }
                    }
                }
            }
            "ObservationEvent" -> {
                // Tool observations can carry screenshots. They are not chat messages, but
                // an image-only observation must still be visible instead of disappearing.
                val images = imageUrls(event)
                if (images.isEmpty()) {
                    Mapped.Ignored
                } else {
                    Mapped.Message(id, contentText(event), mine = false, timestampMs = timestamp, images = images)
                }
            }
            "ActionEvent" -> {
                val summary = event.str("summary")?.takeIf { it.isNotBlank() }
                val tool = event.str("tool_name")?.takeIf { it.isNotBlank() }
                val tasks = if (tool == "task_tracker") taskList(event) else null
                if (tasks != null) {
                    Mapped.TaskList(id = id, tasks = tasks, timestampMs = timestamp)
                } else {
                    Mapped.Activity(
                        id = id,
                        label = summary ?: tool ?: "aksi",
                        detail = activityDetail(event).ifBlank {
                            if (summary != null) tool.orEmpty() else ""
                        },
                        timestampMs = timestamp,
                    )
                }
            }
            "ConversationStateUpdateEvent" -> {
                val key = event.str("key")
                val value = event["value"] as? JsonObject
                when (key) {
                    "execution_status" -> Mapped.Status(event.str("value"))
                    "stats" -> contextStatus(value)
                    "full_state" -> {
                        val stats = value?.get("stats") as? JsonObject
                        contextStatus(stats, label = value?.str("execution_status"))
                    }
                    null -> Mapped.Status(event.str("value"))
                    else -> Mapped.Ignored
                }
            }
            else -> Mapped.Ignored
        }
    }

    fun messageText(event: JsonObject): String = contentText(event)

    /** Visible text only: reasoning parts and markdown image syntax are not part of the answer. */
    private fun contentText(event: JsonObject): String = MARKDOWN_IMAGE.replace(rawText(event), "").trim()

    private fun rawText(event: JsonObject): String {
        val parts = contentParts(event)
        val fromParts = parts?.joinToString("") { part ->
            val obj = part as? JsonObject ?: return@joinToString ""
            val type = obj.str("type")
            if (type == "text" || type == null) obj.str("text").orEmpty() else ""
        }.orEmpty()
        return fromParts.ifBlank { event.str("message").orEmpty() }.trim()
    }

    private fun imageUrls(event: JsonObject): List<String> {
        val markdown = MARKDOWN_IMAGE.findAll(rawText(event)).map { it.groupValues[1] }.toList()
        val parts = contentParts(event) ?: return markdown
        return (
            parts.flatMap { part ->
                val obj = part as? JsonObject ?: return@flatMap emptyList()
                if (obj.str("type") != "image") return@flatMap emptyList()
                when (val urls = obj["image_urls"]) {
                    is JsonArray -> urls.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    is JsonPrimitive -> listOfNotNull(urls.contentOrNull)
                    else -> emptyList()
                }.filter { it.isNotBlank() }
            } + markdown
            ).distinct()
    }

    /** MessageEvent uses llm_message.content; ObservationEvent uses observation.content. */
    private fun contentParts(event: JsonObject): JsonArray? =
        (event["llm_message"] as? JsonObject)?.get("content") as? JsonArray
            ?: (event["observation"] as? JsonObject)?.get("content") as? JsonArray

    private fun contextStatus(stats: JsonObject?, label: String? = null): Mapped.Status {
        val metrics = stats?.get("usage_to_metrics") as? JsonObject ?: return Mapped.Status(label)
        var contextWindow = 0
        var perTurnToken = 0
        metrics.values.forEach { metric ->
            val usage = (metric as? JsonObject)?.get("accumulated_token_usage") as? JsonObject
                ?: return@forEach
            contextWindow = maxOf(contextWindow, usage.int("context_window"))
            perTurnToken = maxOf(perTurnToken, usage.int("per_turn_token"))
        }
        return Mapped.Status(
            label = label,
            contextWindow = contextWindow.takeIf { it > 0 },
            perTurnToken = perTurnToken.takeIf { it > 0 },
        )
    }

    /**
     * The agent's reasoning. OpenHands has shipped it in three shapes, so all are read:
     * `reasoning_content`, `thinking_blocks[]`, and content parts typed "thinking".
     */
    private fun reasoningText(event: JsonObject): String {
        val llm = event["llm_message"] as? JsonObject ?: return ""
        val direct = llm.str("reasoning_content").orEmpty().trim()
        if (direct.isNotEmpty()) return direct
        val blocks = (llm["thinking_blocks"] as? JsonArray)?.joinToString("\n") { block ->
            val obj = block as? JsonObject ?: return@joinToString ""
            obj.str("thinking") ?: obj.str("text") ?: obj.str("content").orEmpty()
        }.orEmpty().trim()
        if (blocks.isNotEmpty()) return blocks
        return (llm["content"] as? JsonArray)?.joinToString("") { part ->
            val obj = part as? JsonObject ?: return@joinToString ""
            if (obj.str("type") == "thinking") {
                obj.str("thinking") ?: obj.str("text").orEmpty()
            } else {
                ""
            }
        }.orEmpty().trim()
    }

    /**
     * The task_tracker plan can arrive under `action`, `args`, or the event root. An empty
     * list is not a plan update; the caller then falls back to a normal activity chip.
     */
    private fun taskList(event: JsonObject): List<AgentTask>? {
        val containers = listOfNotNull(
            event["action"] as? JsonObject,
            event["args"] as? JsonObject,
            event,
        )
        for (container in containers) {
            val array = container["task_list"] as? JsonArray ?: continue
            val tasks = array.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val title = obj.str("title")?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                AgentTask(
                    title = title,
                    status = when (obj.str("status")?.lowercase()) {
                        "done" -> AgentTaskStatus.DONE
                        "in_progress", "in-progress", "running" -> AgentTaskStatus.IN_PROGRESS
                        else -> AgentTaskStatus.TODO
                    },
                    notes = obj.str("notes").orEmpty(),
                )
            }
            if (tasks.isNotEmpty()) return tasks
        }
        return null
    }

    /**
     * A short, redacted hint of what the tool actually did. The server has shipped the
     * arguments under both `action` and `args`, so both are read before giving up.
     */
    private fun activityDetail(event: JsonObject): String {
        val action = event["action"] as? JsonObject
        val args = event["args"] as? JsonObject
        val keys = listOf("command", "path", "query", "url", "content")
        val raw = keys.firstNotNullOfOrNull { key ->
            action?.str(key)?.takeIf { it.isNotBlank() }
                ?: args?.str(key)?.takeIf { it.isNotBlank() }
                ?: event.str(key)?.takeIf { it.isNotBlank() }
        }.orEmpty()
        return Redact.text(raw.replace('\n', ' ').trim()).take(ACTIVITY_DETAIL_MAX)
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

    private fun JsonObject.int(key: String): Int = runCatching {
        (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
    }.getOrDefault(0)
}
