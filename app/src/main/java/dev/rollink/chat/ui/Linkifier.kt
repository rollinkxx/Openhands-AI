package dev.rollink.chat.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink

private val UrlPattern = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"']+""")
private val TrailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}')

/**
 * Turns plain URLs into tappable links without changing the visible text. A trailing
 * sentence mark is kept outside the link, so "see https://example.com." opens the host.
 */
fun linkify(text: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    UrlPattern.findAll(text).forEach { match ->
        val raw = match.value
        val trimmed = raw.trimEnd { it in TrailingPunctuation }
        if (trimmed.length <= "https://".length && !trimmed.startsWith("www.", ignoreCase = true)) {
            return@forEach
        }
        append(text.substring(cursor, match.range.first))
        val url = if (trimmed.startsWith("www.", ignoreCase = true)) "https://$trimmed" else trimmed
        withLink(
            LinkAnnotation.Url(
                url = url,
                styles = TextLinkStyles(
                    style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                ),
            ),
        ) {
            append(trimmed)
        }
        append(raw.substring(trimmed.length))
        cursor = match.range.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}
