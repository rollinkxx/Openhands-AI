package dev.rollink.chat.domain

import java.util.Locale
import kotlin.math.roundToInt

private const val THOUSAND = 1_000
private const val MILLION = 1_000_000
private const val PERCENT = 100.0

/** Compact token counts for the context-window badge: 213_400 -> "213.4k". */
fun formatTokenCount(tokens: Int): String = when {
    tokens >= MILLION -> String.format(Locale.US, "%.1fM", tokens / MILLION.toDouble())
    tokens >= THOUSAND -> String.format(Locale.US, "%.1fk", tokens / THOUSAND.toDouble())
    else -> tokens.toString()
}

/** Percentage of the context window in use, or null when the window is unknown. */
fun contextPercent(perTurnToken: Int, contextWindow: Int): Int? {
    if (contextWindow <= 0) return null
    return ((perTurnToken.toDouble() / contextWindow) * PERCENT).roundToInt().coerceIn(0, PERCENT.toInt())
}
