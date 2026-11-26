package dev.rollink.chat.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkifierTest {

    private val color = Color(0xFF00695C)

    @Test
    fun `plain text is unchanged`() {
        val linked = linkify("tidak ada tautan di sini", color)
        assertEquals("tidak ada tautan di sini", linked.text)
        assertTrue(linked.getLinkAnnotations(0, linked.length).isEmpty())
    }

    @Test
    fun `https url becomes a link and keeps trailing punctuation outside`() {
        val linked = linkify("Lihat https://example.com/docs.", color)
        assertEquals("Lihat https://example.com/docs.", linked.text)
        val links = linked.getLinkAnnotations(0, linked.length)
        assertEquals(1, links.size)
        assertEquals("https://example.com/docs", (links.single().item as LinkAnnotation.Url).url)
    }

    @Test
    fun `www url gets an https scheme`() {
        val linked = linkify("buka www.example.com sekarang", color)
        val link = linked.getLinkAnnotations(0, linked.length).single().item as LinkAnnotation.Url
        assertEquals("https://www.example.com", link.url)
    }

    @Test
    fun `multiple urls are all linked`() {
        val linked = linkify("https://a.test dan http://b.test/path?q=1", color)
        assertEquals(2, linked.getLinkAnnotations(0, linked.length).size)
    }
}
