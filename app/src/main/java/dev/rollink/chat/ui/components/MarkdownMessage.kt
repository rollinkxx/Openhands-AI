package dev.rollink.chat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.highlightOccurrences
import dev.rollink.chat.ui.linkify

@Composable
fun MarkdownMessage(text: String, modifier: Modifier = Modifier, highlight: String? = null) {
    val palette = LocalPalette.current
    Column(modifier) {
        parseMarkdownSegments(text).forEach { segment ->
            when (segment) {
                is MarkdownSegment.Text -> if (segment.text.isNotBlank()) {
                    BasicText(
                        text = highlightOccurrences(
                            linkify(segment.text, palette.link, palette.dateChip),
                            highlight.orEmpty(),
                            palette.brand.copy(alpha = 0.28f),
                        ),
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                        ),
                    )
                }
                is MarkdownSegment.Code -> CodeBlock(
                    language = segment.language,
                    code = segment.code,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun CodeBlock(language: String, code: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.composer, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("code-block"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = language.ifBlank { stringResource(R.string.code_fallback) },
                modifier = Modifier.weight(1f),
                style = TextStyle(color = palette.textSecondary, fontSize = 10.sp),
            )
            BasicText(
                text = stringResource(R.string.code_copy),
                modifier = Modifier
                    .clickable(role = Role.Button) {
                        clipboard.setText(AnnotatedString(code))
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag("code-copy"),
                style = TextStyle(color = palette.link, fontSize = 11.sp),
            )
        }
        Spacer(Modifier.width(2.dp))
        BasicText(
            text = code,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(top = 4.dp),
            style = TextStyle(
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
        )
    }
}
