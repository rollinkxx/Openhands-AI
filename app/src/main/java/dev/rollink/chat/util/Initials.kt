package dev.rollink.chat.util

/**
 * Initials shown in the chat header avatar, WhatsApp style.
 * Empty or blank names fall back to "?" so the avatar is never blank.
 */
object Initials {
    fun of(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        return words.take(2).joinToString("") { it.first().uppercase() }
    }
}
