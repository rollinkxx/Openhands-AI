package dev.rollink.chat.domain

import dev.rollink.chat.ui.ChatEntry
import dev.rollink.chat.ui.ChatRow
import dev.rollink.chat.ui.chatEntries
import dev.rollink.chat.ui.dayLabel
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptDateTest {

    private val today: LocalDate = LocalDate.of(2026, 11, 27)
    private val zone: ZoneId = ZoneId.systemDefault()
    private val dayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())

    private fun at(day: LocalDate, hour: Int = 12): Long = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun bubble(id: String, day: LocalDate, hour: Int = 12): ChatRow =
        ChatRow.Bubble(ChatMessage(id, "halo", mine = true, timestampMs = at(day, hour)))

    @Test
    fun `today is labelled today`() {
        assertEquals("HARI INI", dayLabel(today, today))
    }

    @Test
    fun `yesterday is labelled yesterday`() {
        assertEquals("KEMARIN", dayLabel(today.minusDays(1), today))
    }

    @Test
    fun `day labels can come from resources`() {
        assertEquals("TODAY", dayLabel(today, today, todayLabel = "TODAY", yesterdayLabel = "YESTERDAY"))
        assertEquals(
            "YESTERDAY",
            dayLabel(today.minusDays(1), today, todayLabel = "TODAY", yesterdayLabel = "YESTERDAY"),
        )
    }

    @Test
    fun `older history shows its own date`() {
        val day = LocalDate.of(2026, 9, 14)
        assertEquals(dayFormat.format(day), dayLabel(day, today))
    }

    @Test
    fun `two days get two separators in order`() {
        val entries = chatEntries(
            listOf(bubble("a", today.minusDays(1)), bubble("b", today)),
            today,
        )

        assertEquals(4, entries.size)
        assertEquals("KEMARIN", (entries[0] as ChatEntry.Day).label)
        assertEquals("HARI INI", (entries[2] as ChatEntry.Day).label)
    }

    @Test
    fun `rows on the same day share one separator`() {
        val entries = chatEntries(
            listOf(bubble("a", today, hour = 8), bubble("b", today, hour = 20)),
            today,
        )

        assertEquals(3, entries.size)
        assertEquals(1, entries.count { it is ChatEntry.Day })
        assertEquals("HARI INI", (entries[0] as ChatEntry.Day).label)
    }

    @Test
    fun `an empty transcript has no entries`() {
        assertTrue(chatEntries(emptyList(), today).isEmpty())
    }
}
