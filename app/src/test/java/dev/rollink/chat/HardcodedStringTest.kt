package dev.rollink.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Compose has no lint rule for hardcoded text, so this walks the UI sources instead: any
 * `text = "..."`-style literal with letters in it must become a string resource.
 */
class HardcodedStringTest {

    private val literal = Regex("""\b(text|label|title|contentDescription)\s*=\s*"([^"]*)"""")
    private val hasLetter = Regex("[A-Za-z]")
    private val allowed = setOf("✓✓")

    @Test
    fun `user visible text comes from string resources`() {
        val uiRoot = File("src/main/java/dev/rollink/chat/ui")
        assertTrue("UI sources not found at ${uiRoot.absolutePath}", uiRoot.isDirectory)

        val offenders = uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().asSequence().mapIndexedNotNull { index, line ->
                    val match = literal.find(line) ?: return@mapIndexedNotNull null
                    val value = match.groupValues[2]
                    if (value.contains("$")) return@mapIndexedNotNull null
                    if (!hasLetter.containsMatchIn(value)) return@mapIndexedNotNull null
                    if (value in allowed) return@mapIndexedNotNull null
                    if (line.contains("rememberInfiniteTransition")) return@mapIndexedNotNull null
                    "${file.name}:${index + 1}: $value"
                }
            }
            .toList()

        assertTrue(
            "hardcoded UI text, move it to res/values/strings.xml:\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
