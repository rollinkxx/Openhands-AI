package dev.rollink.chat.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

private val UrlPattern = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"']+""")
private val InlinePattern = Regex(
    """(\*\*[^*\n]+\*\*)|(`[^`\n]+`)|(?i)\b(?:https?://|www\.)[^\s<>"']+""",
)
private val TrailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}')
private const val BOLD_MARKER = "**"
private const val CODE_MARKER = "`"
private const val MIN_BOLD_LENGTH = 4
private const val MIN_CODE_LENGTH = 2
private const val URL_SCHEME = "https://"

/**
 * Turns inline Markdown (bold and code) and plain URLs into styled, tappable text without
 * changing the visible words. A trailing sentence mark stays outside the link.
 */
fun linkify(text: String, linkColor: Color, codeBackground: Color = Color.Transparent): AnnotatedString =
    buildAnnotatedString {
        var cursor = 0
        InlinePattern.findAll(text).forEach { match ->
            val raw = match.value
            append(text.substring(cursor, match.range.first))
            when {
                raw.startsWith(BOLD_MARKER) && raw.endsWith(BOLD_MARKER) && raw.length > MIN_BOLD_LENGTH -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(raw.substring(BOLD_MARKER.length, raw.length - BOLD_MARKER.length))
                    }
                }
                raw.startsWith(CODE_MARKER) && raw.endsWith(CODE_MARKER) && raw.length > MIN_CODE_LENGTH -> {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                        append(raw.substring(CODE_MARKER.length, raw.length - CODE_MARKER.length))
                    }
                }
                else -> {
                    val trimmed = raw.trimEnd { it in TrailingPunctuation }
                    if (trimmed.length <= URL_SCHEME.length && !trimmed.startsWith("www.", ignoreCase = true)) {
                        append(raw)
                    } else {
                        val url = if (trimmed.startsWith("www.", ignoreCase = true)) {
                            "https://$trimmed"
                        } else {
                            trimmed
                        }
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ),
                            ),
                        ) {
                            append(trimmed)
                        }
                        append(raw.substring(trimmed.length))
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }

/**
 * Marks every occurrence of [needle] without disturbing the styles already applied to the
 * text, so a search hit stays bold/linked exactly as it was.
 */
fun highlightOccurrences(text: AnnotatedString, needle: String, background: Color): AnnotatedString {
    if (needle.isBlank()) return text
    val builder = AnnotatedString.Builder(text)
    var from = 0
    while (from <= text.text.length - needle.length) {
        val at = text.text.indexOf(needle, from, ignoreCase = true)
        if (at < 0) break
        builder.addStyle(SpanStyle(background = background), at, at + needle.length)
        from = at + needle.length
    }
    return builder.toAnnotatedString()
}

/** Kept for callers that only need URL detection. */
internal fun hasUrl(text: String): Boolean = UrlPattern.containsMatchIn(text)
