package dev.rollink.chat.domain

import dev.rollink.chat.ui.ChatRow
import dev.rollink.chat.ui.transcriptDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TranscriptDateTest {

    private fun rowsFor(timestampMs: Long): List<ChatRow> = listOf(
        ChatRow.Bubble(ChatMessage("m1", "halo", mine = true, timestampMs = timestampMs)),
    )

    private val dayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("id", "ID"))

    @Test
    fun `a transcript from today says today`() {
        assertEquals("HARI INI", transcriptDate(rowsFor(System.currentTimeMillis()), ChatUiState()))
    }

    @Test
    fun `yesterday is not labelled today`() {
        val yesterday = System.currentTimeMillis() - 24 * 3_600_000L
        assertEquals("KEMARIN", transcriptDate(rowsFor(yesterday), ChatUiState()))
    }

    @Test
    fun `older history shows its own date`() {
        val old = Instant.parse("2026-09-14T09:00:00Z").toEpochMilli()
        val expected = dayFormat.format(Instant.ofEpochMilli(old).atZone(ZoneId.systemDefault()).toLocalDate())
        assertEquals(expected, transcriptDate(rowsFor(old), ChatUiState()))
    }

    @Test
    fun `an empty transcript keeps the neutral label`() {
        assertEquals("HARI INI", transcriptDate(emptyList(), ChatUiState()))
    }
}
