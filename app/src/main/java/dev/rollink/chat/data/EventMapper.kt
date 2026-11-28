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

/** `<img …>` in either case; the attributes are read separately so quotes may vary. */
private val HTML_IMG_TAG = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
private val HTML_IMG_SOURCE = Regex(
    """(?:^|\s)(data-src|src)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""",
    RegexOption.IGNORE_CASE,
)

/**
 * A script or style body is code, not prose: the whole block goes, not just the tags.
 * The body is matched with an unrolled loop so a long dump without a closing tag cannot
 * make the scan quadratic.
 */
private val HTML_OPAQUE_BLOCK = Regex(
    """<(script|style)\b[^>]*>(?:[^<]|<(?!/\1))*</\1\s*>""",
    RegexOption.IGNORE_CASE,
)

/** Block boundaries become line breaks so two paragraphs are not glued together. */
private val HTML_LINE_BREAK = Regex(
    """<\s*/?\s*(?:br|p|div|li|tr|h[1-6]|blockquote|pre)\b[^>]*>""",
    RegexOption.IGNORE_CASE,
)

/**
 * A tag candidate. Attributes must be well formed, so prose such as `a<b and c>d` is left
 * alone, and an opening tag is only removed when its name is a known element.
 */
private val HTML_TAG = Regex(
    """<\s*(/?)\s*([a-zA-Z][a-zA-Z0-9:_.-]*)""" +
        """(?:\s+[a-zA-Z_:][-a-zA-Z0-9:_.]*(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s"'<>]+))?)*""" +
        """\s*/?\s*>""",
)

/** Elements the agent's HTML/XML dumps wrap their prose in; closing tags go regardless. */
private val HTML_TAGS = setOf(
    "html", "head", "body", "meta", "title", "link", "base", "script", "style", "iframe",
    "div", "p", "br", "hr", "span", "a", "img", "ul", "ol", "li", "dl", "dt", "dd",
    "table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption",
    "section", "article", "header", "footer", "nav", "main", "aside", "figure", "figcaption",
    "form", "input", "button", "label", "select", "option", "textarea",
    "pre", "code", "blockquote", "strong", "em", "b", "i", "u", "s", "small", "sub", "sup",
    "h1", "h2", "h3", "h4", "h5", "h6", "video", "audio", "source", "svg", "path", "canvas",
    "webpage_content", "content", "document", "summary", "details",
)

/** `&amp;` must be decoded last or `&amp;lt;` would turn into a tag. */
private val HTML_ENTITIES = listOf(
    "&nbsp;" to " ",
    "&lt;" to "<",
    "&gt;" to ">",
    "&quot;" to "\"",
    "&#39;" to "'",
    "&apos;" to "'",
    "&amp;" to "&",
)

/** Doctypes and comments are markup, not prose. */
private val HTML_DECLARATION = Regex("""<![^>]*>""")
private val HTML_COMMENT = Regex("""<!--(?:[^-]|-(?!->))*-->""")

/** Fenced code keeps its tags and entities: a code sample is shown verbatim. */
private val CODE_FENCE = Regex("```.*?```", RegexOption.DOT_MATCHES_ALL)
private val EXTRA_NEWLINES = Regex("""\n{3,}""")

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
                    else -> Mapped.Ignored
                }
            }
            "ObservationEvent" -> {
                // Tool output is activity detail, never chat prose. Only explicit image parts
                // are attachments; a Markdown image inside a log (for example a Dependabot
                // badge) must not turn the whole log into a message bubble.
                val images = contentArrays(event).flatMap { imageParts(it) }.filter { it.isNotBlank() }.distinct()
                if (images.isEmpty()) {
                    Mapped.Ignored
                } else {
                    Mapped.Message(id, text = "", mine = false, timestampMs = timestamp, images = images)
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

    /** Visible text only: markup, reasoning parts and image syntax are not part of the answer. */
    private fun contentText(event: JsonObject): String = tidy(removeMarkup(MARKDOWN_IMAGE.replace(rawText(event), "")))

    /**
     * The server has shipped the answer in every one of these places. A bare string in
     * `llm_message.content` used to fall through to `Mapped.Ignored`, so the agent's final
     * reply vanished while its tool activity still showed as a chip.
     */
    private fun rawText(event: JsonObject): String {
        val llm = event["llm_message"] as? JsonObject
        val observation = event["observation"] as? JsonObject
        val body = listOfNotNull(
            llm?.get("content") as? JsonArray,
            observation?.get("content") as? JsonArray,
        ).joinToString("") { textParts(it) }
        if (body.isNotBlank()) return body.trim()
        val extended = listOfNotNull(
            llm?.get("extended_content") as? JsonArray,
            event["extended_content"] as? JsonArray,
            event["content"] as? JsonArray,
        ).joinToString("") { textParts(it) }
        if (extended.isNotBlank()) return extended.trim()
        return listOfNotNull(
            (llm?.get("content") as? JsonPrimitive)?.contentOrNull,
            (observation?.get("content") as? JsonPrimitive)?.contentOrNull,
            (event["content"] as? JsonPrimitive)?.contentOrNull,
            (event["text"] as? JsonPrimitive)?.contentOrNull,
            event.str("message"),
        ).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    /** Reasoning parts are excluded on purpose: only `text` (or untyped) parts are prose. */
    private fun textParts(parts: JsonArray): String = parts.joinToString("") { part ->
        val obj = part as? JsonObject ?: return@joinToString ""
        val type = obj.str("type")
        if (type == "text" || type == null) obj.str("text").orEmpty() else ""
    }

    private fun imageUrls(event: JsonObject): List<String> {
        val raw = rawText(event)
        val markdown = MARKDOWN_IMAGE.findAll(raw).map { it.groupValues[1] }.toList()
        val html = htmlImageUrls(raw)
        val parts = contentArrays(event).flatMap { imageParts(it) }
        return (markdown + html + parts).filter { it.isNotBlank() }.distinct()
    }

    /** Every place the server has put content parts: body, observation, extended parts. */
    private fun contentArrays(event: JsonObject): List<JsonArray> {
        val llm = event["llm_message"] as? JsonObject
        val observation = event["observation"] as? JsonObject
        return listOfNotNull(
            llm?.get("content") as? JsonArray,
            observation?.get("content") as? JsonArray,
            llm?.get("extended_content") as? JsonArray,
            event["extended_content"] as? JsonArray,
            event["content"] as? JsonArray,
        )
    }

    private fun imageParts(parts: JsonArray): List<String> = parts.flatMap { part ->
        val obj = part as? JsonObject ?: return@flatMap emptyList()
        if (obj.str("type") != "image") return@flatMap emptyList()
        when (val urls = obj["image_urls"]) {
            is JsonArray -> urls.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonPrimitive -> listOfNotNull(urls.contentOrNull)
            else -> emptyList()
        }
    }

    /** `data-src` (the deferred real source) wins over `src`; quotes may be any style. */
    private fun htmlImageSource(tag: String): String? {
        val sources = HTML_IMG_SOURCE.findAll(tag).mapNotNull { attr ->
            val url = attr.groupValues.drop(2).firstOrNull { it.isNotBlank() }?.trimEnd('/')
            url?.takeIf { it.isNotBlank() }?.let { attr.groupValues[1].lowercase() to it }
        }.toList()
        return (sources.firstOrNull { it.first == "data-src" } ?: sources.firstOrNull())?.second
    }

    private fun htmlImageUrls(raw: String): List<String> =
        HTML_IMG_TAG.findAll(raw).mapNotNull { htmlImageSource(it.value) }.toList()

    /** Sanitises prose but leaves fenced code samples exactly as the agent wrote them. */
    private fun removeMarkup(raw: String): String {
        val out = StringBuilder(raw.length)
        var last = 0
        CODE_FENCE.findAll(raw).forEach { fence ->
            out.append(removeHtml(raw.substring(last, fence.range.first)))
            out.append(fence.value)
            last = fence.range.last + 1
        }
        out.append(removeHtml(raw.substring(last)))
        return out.toString()
    }

    private fun removeHtml(raw: String): String {
        if ('<' !in raw && '&' !in raw) return raw
        var text = HTML_COMMENT.replace(raw, " ")
        text = HTML_OPAQUE_BLOCK.replace(text, " ")
        text = HTML_DECLARATION.replace(text, "")
        text = HTML_IMG_TAG.replace(text, "")
        text = HTML_LINE_BREAK.replace(text, "\n")
        text = HTML_TAG.replace(text) { tag ->
            val closing = tag.groupValues[1] == "/"
            if (closing || tag.groupValues[2].lowercase() in HTML_TAGS) "" else tag.value
        }
        return decodeEntities(text)
    }

    private fun decodeEntities(raw: String): String {
        if ('&' !in raw) return raw
        var text = raw
        HTML_ENTITIES.forEach { (entity, character) -> text = text.replace(entity, character) }
        return text
    }

    private fun tidy(raw: String): String = raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(EXTRA_NEWLINES, "\n\n")
        .trim()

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
