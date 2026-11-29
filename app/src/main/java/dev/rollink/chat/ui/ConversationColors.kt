@file:Suppress("MagicNumber")

package dev.rollink.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Stable per-conversation colors. Every entry has at least 5:1 contrast against white,
 * so the initials stay readable in both themes; the initials remain the primary cue.
 */
private val ConversationColors = listOf(
    Color(0xFF00695C),
    Color(0xFF4527A0),
    Color(0xFFAD1457),
    Color(0xFF1565C0),
    Color(0xFF2E7D32),
    Color(0xFF6A1B9A),
    Color(0xFFBF360C),
    Color(0xFF37474F),
)

fun conversationColor(id: String): Color =
    ConversationColors[Math.floorMod(id.lowercase(Locale.US).hashCode(), ConversationColors.size)]

@Composable
fun ConversationAvatar(
    initials: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    textSize: TextUnit = 14.sp,
    ringColor: Color? = null,
    ringWidth: Dp = 2.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .then(if (ringColor != null) Modifier.border(ringWidth, ringColor, CircleShape) else Modifier)
            .padding(if (ringColor != null) ringWidth else 0.dp)
            .background(color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = initials,
            style = TextStyle(
                color = Color.White,
                fontSize = textSize,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}
