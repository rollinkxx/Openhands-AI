package dev.rollink.chat.util

import android.util.Log
import dev.rollink.chat.BuildConfig

/**
 * Structured, bounded logging. Events stay in a small in-memory ring so a crash report can
 * carry the last steps without writing anything to disk; logcat is only used in debug builds.
 * Field values are redacted, and callers pass identifiers rather than conversation content.
 */
object Logx {

    private const val MAX_ENTRIES = 200

    private val entries = ArrayDeque<String>()
    private val lock = Any()

    fun i(tag: String, message: String, vararg fields: Pair<String, Any?>) =
        log(Log.INFO, "I", tag, message, fields, null)

    fun w(tag: String, message: String, vararg fields: Pair<String, Any?>) =
        log(Log.WARN, "W", tag, message, fields, null)

    fun e(tag: String, message: String, error: Throwable? = null, vararg fields: Pair<String, Any?>) =
        log(Log.ERROR, "E", tag, message, fields, error)

    fun snapshot(): String = synchronized(lock) {
        if (entries.isEmpty()) "belum ada catatan" else entries.joinToString("\n")
    }

    fun clear() = synchronized(lock) { entries.clear() }

    private fun log(
        priority: Int,
        level: String,
        tag: String,
        message: String,
        fields: Array<out Pair<String, Any?>>,
        error: Throwable?,
    ) {
        val line = buildString {
            append(level).append(' ').append(tag).append(": ").append(message)
            if (fields.isNotEmpty()) {
                fields.joinTo(this, separator = " ", prefix = "{", postfix = "}") { (key, value) ->
                    "$key=$value"
                }
            }
            if (error != null) {
                append(" ! ").append(error.javaClass.simpleName).append(": ")
                    .append(error.message.orEmpty())
            }
        }.let(Redact::text)

        synchronized(lock) {
            entries.addLast(line)
            while (entries.size > MAX_ENTRIES) entries.removeFirst()
        }
        if (BuildConfig.DEBUG) runCatching { Log.println(priority, tag, line) }
    }
}
