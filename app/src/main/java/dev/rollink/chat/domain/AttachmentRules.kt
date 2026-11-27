package dev.rollink.chat.domain

/**
 * Composer attachment limits and picker MIME filters. Kept out of the composable so the
 * boundary cases can be tested without rendering a picker.
 */
object AttachmentRules {
    const val MAX_ATTACHMENTS = 5
    const val MAX_TOTAL_BYTES = 8L * 1024 * 1024
    const val IMAGE_MIME = "image/*"
    const val DOCUMENT_MIME = "*/*"

    fun withinLimits(count: Int, totalBytes: Long): Boolean =
        count in 0..MAX_ATTACHMENTS && totalBytes <= MAX_TOTAL_BYTES

    fun isImage(mimeType: String?): Boolean = mimeType?.startsWith("image/") == true
}
