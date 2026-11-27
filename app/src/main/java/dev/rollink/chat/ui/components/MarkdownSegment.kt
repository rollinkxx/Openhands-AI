package dev.rollink.chat.ui.components

private const val FENCE = "```"
private const val FENCE_LENGTH = 3

internal sealed interface MarkdownSegment {
    data class Text(val text: String) : MarkdownSegment
    data class Code(val language: String, val code: String) : MarkdownSegment
}

/**
 * Splits fenced code from prose. An unterminated fence is still shown as code, because
 * dropping the rest of a streaming answer is worse than showing it without a fence.
 */
@Suppress("LoopWithTooManyJumpStatements")
internal fun parseMarkdownSegments(raw: String): List<MarkdownSegment> {
    if (FENCE !in raw) return listOf(MarkdownSegment.Text(raw))
    val out = ArrayList<MarkdownSegment>()
    var cursor = 0
    while (cursor < raw.length) {
        val start = raw.indexOf(FENCE, cursor)
        if (start < 0) {
            if (cursor < raw.length) out += MarkdownSegment.Text(raw.substring(cursor))
            break
        }
        if (start > cursor) out += MarkdownSegment.Text(raw.substring(cursor, start))
        val afterFence = start + FENCE_LENGTH
        val newline = raw.indexOf('\n', afterFence)
        val language = if (newline >= 0) raw.substring(afterFence, newline).trim() else ""
        val codeStart = if (newline >= 0) newline + 1 else afterFence
        val end = raw.indexOf(FENCE, codeStart)
        if (end < 0) {
            out += MarkdownSegment.Code(language, raw.substring(codeStart).trimEnd('\n'))
            break
        }
        out += MarkdownSegment.Code(language, raw.substring(codeStart, end).trimEnd('\n'))
        cursor = end + FENCE_LENGTH
    }
    return out
}
