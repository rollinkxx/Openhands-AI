package dev.rollink.chat.util

/**
 * Removes credentials and personal data before anything is written to a log or a crash
 * report. Defence in depth: callers should never pass secrets in the first place.
 */
object Redact {

    private class Rule(val pattern: Regex, val replacement: String)

    private val rules = listOf(
        Rule(Regex("""(?i)\bbearer\s+[A-Za-z0-9._~+/=-]{6,}"""), "Bearer [redacted]"),
        Rule(
            Regex("""\b(?:pat|sk|pk|ghp|gho|ghu|ghs|ghr|glpat|xox[abposr]|AKIA)[-_]?[A-Za-z0-9._-]{8,}"""),
            "[redacted-key]",
        ),
        Rule(
            Regex("""\beyJ[A-Za-z0-9_-]{5,}\.[A-Za-z0-9_-]{5,}\.[A-Za-z0-9_-]{5,}"""),
            "[redacted-jwt]",
        ),
        Rule(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "[redacted-email]"),
        Rule(Regex("""\b[A-Za-z0-9+/]{40,}={0,2}"""), "[redacted-blob]"),
    )

    fun text(input: String): String =
        rules.fold(input) { acc, rule -> rule.pattern.replace(acc, rule.replacement) }
}
