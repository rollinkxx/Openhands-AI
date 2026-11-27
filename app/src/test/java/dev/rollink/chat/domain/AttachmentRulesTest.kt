package dev.rollink.chat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentRulesTest {

    @Test
    fun `five attachments fit but a sixth does not`() {
        assertTrue(AttachmentRules.withinLimits(AttachmentRules.MAX_ATTACHMENTS, 1))
        assertFalse(AttachmentRules.withinLimits(AttachmentRules.MAX_ATTACHMENTS + 1, 1))
    }

    @Test
    fun `the total size cap is inclusive`() {
        assertTrue(AttachmentRules.withinLimits(1, AttachmentRules.MAX_TOTAL_BYTES))
        assertFalse(AttachmentRules.withinLimits(1, AttachmentRules.MAX_TOTAL_BYTES + 1))
    }

    @Test
    fun `empty picks are inside the limits`() {
        assertTrue(AttachmentRules.withinLimits(0, 0))
    }

    @Test
    fun `only image mime types count as images`() {
        assertTrue(AttachmentRules.isImage("image/png"))
        assertTrue(AttachmentRules.isImage("image/jpeg"))
        assertFalse(AttachmentRules.isImage("application/pdf"))
        assertFalse(AttachmentRules.isImage("text/plain"))
        assertFalse(AttachmentRules.isImage(null))
    }

    @Test
    fun `the pickers keep the documented mime filters`() {
        assertEquals("image/*", AttachmentRules.IMAGE_MIME)
        assertEquals("*/*", AttachmentRules.DOCUMENT_MIME)
    }
}
