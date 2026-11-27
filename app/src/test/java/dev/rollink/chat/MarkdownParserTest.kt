package dev.rollink.chat

import dev.rollink.chat.ui.components.MarkdownSegment
import dev.rollink.chat.ui.components.parseMarkdownSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test
    fun `plain text stays one segment`() {
        val segments = parseMarkdownSegments("halo **dunia**")
        assertEquals(1, segments.size)
        assertTrue(segments.single() is MarkdownSegment.Text)
    }

    @Test
    fun `fenced code is separated with its language`() {
        val segments = parseMarkdownSegments("before\n```kotlin\nval x = 1\n```\nafter")
        assertEquals(3, segments.size)
        assertEquals("before\n", (segments[0] as MarkdownSegment.Text).text)
        assertEquals("kotlin", (segments[1] as MarkdownSegment.Code).language)
        assertEquals("val x = 1", (segments[1] as MarkdownSegment.Code).code)
        assertEquals("\nafter", (segments[2] as MarkdownSegment.Text).text)
    }

    @Test
    fun `an unterminated fence still renders as code`() {
        val segments = parseMarkdownSegments("```bash\nls -la")
        assertEquals(1, segments.size)
        assertEquals("ls -la", (segments.single() as MarkdownSegment.Code).code)
    }
}
