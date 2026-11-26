package dev.rollink.chat.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EventMapperTest {

    private fun event(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `agent message text is joined from text parts`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"e1","kind":"MessageEvent","source":"agent","timestamp":"2026-11-24T10:00:00Z",
                 "llm_message":{"role":"assistant","content":[{"type":"text","text":"Halo "},{"type":"text","text":"dunia"}]}}
                """.trimIndent(),
            ),
        )
        assertTrue(mapped is EventMapper.Mapped.Message)
        val message = mapped as EventMapper.Mapped.Message
        assertEquals("Halo dunia", message.text)
        assertEquals(false, message.mine)
        assertEquals("e1", message.id)
        assertTrue(message.timestampMs > 0)
    }

    @Test
    fun `user message is marked as mine`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"e2","kind":"MessageEvent","source":"user",
                 "llm_message":{"role":"user","content":[{"type":"text","text":"jalankan tes"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(true, mapped.mine)
        assertEquals("jalankan tes", mapped.text)
    }

    @Test
    fun `empty message text is ignored`() {
        val mapped = EventMapper.map(
            event("""{"id":"e3","kind":"MessageEvent","source":"agent","llm_message":{"content":[]}}"""),
        )
        assertEquals(EventMapper.Mapped.Ignored, mapped)
    }

    @Test
    fun `action event becomes an activity label from summary`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"a1","kind":"ActionEvent","tool_name":"terminal","summary":"menjalankan tes"}""",
            ),
        ) as EventMapper.Mapped.Activity
        assertEquals("menjalankan tes", mapped.label)
    }

    @Test
    fun `action event falls back to tool name`() {
        val mapped = EventMapper.map(
            event("""{"id":"a2","kind":"ActionEvent","tool_name":"file_editor"}"""),
        ) as EventMapper.Mapped.Activity
        assertEquals("file_editor", mapped.label)
    }

    @Test
    fun `execution status update is surfaced`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"s1","kind":"ConversationStateUpdateEvent","key":"execution_status","value":"RUNNING"}""",
            ),
        ) as EventMapper.Mapped.Status
        assertEquals("RUNNING", mapped.label)
    }

    @Test
    fun `unknown kinds are ignored`() {
        assertEquals(
            EventMapper.Mapped.Ignored,
            EventMapper.map(event("""{"id":"x","kind":"SomethingNew"}""")),
        )
        assertEquals(
            EventMapper.Mapped.Ignored,
            EventMapper.map(event("""{"kind":"MessageEvent"}""")),
        )
    }

    @Test
    fun `naive server timestamp is treated as utc`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"e5","kind":"MessageEvent","source":"agent","timestamp":"2026-11-25T00:13:39.574851",
                   "llm_message":{"content":[{"type":"text","text":"ok"}]}}""",
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(Instant.parse("2026-11-25T00:13:39.574851Z").toEpochMilli(), mapped.timestampMs)
    }

    @Test
    fun `offset timestamp resolves to the same instant`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"e6","kind":"MessageEvent","source":"agent","timestamp":"2026-11-25T07:13:39.574851+07:00",
                   "llm_message":{"content":[{"type":"text","text":"ok"}]}}""",
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(Instant.parse("2026-11-25T00:13:39.574851Z").toEpochMilli(), mapped.timestampMs)
    }

    @Test
    fun `production agent reply payload is parsed`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"dacb4bad-b829-4905-a198-c5a01ce0360c","timestamp":"2026-11-25T00:13:39.574851",
                   "source":"agent","parent_id":"30a6813e-0571-45a3-a69a-02d7150d4bab",
                   "llm_message":{"role":"assistant","content":[{"cache_prompt":false,"type":"text",
                   "text":"Wa'alaikumussalam warahmatullahi wabarakatuh."}],"tool_calls":null,
                   "tool_call_id":null,"name":null,"reasoning_content":null,"thinking_blocks":[],
                   "responses_reasoning_item":null},"llm_response_id":null,"activated_skills":[],
                   "extended_content":[],"sender":null,"critic_result":null,"kind":"MessageEvent"}""",
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Wa'alaikumussalam warahmatullahi wabarakatuh.", mapped.text)
        assertEquals(false, mapped.mine)
        assertTrue(mapped.timestampMs > 1_700_000_000_000)
    }

    @Test
    fun `execution status update carries its value`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"s1","kind":"ConversationStateUpdateEvent","timestamp":"2026-11-25T00:41:21.969637",
                   "key":"execution_status","value":"running"}""",
            ),
        ) as EventMapper.Mapped.Status
        assertEquals("running", mapped.label)
    }

    @Test
    fun `other state updates carry no status`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"s2","kind":"ConversationStateUpdateEvent","timestamp":"2026-11-25T00:41:21.969637",
                   "key":"stats","value":{"usage_to_metrics":{}}}""",
            ),
        ) as EventMapper.Mapped.Status
        assertNull(mapped.label)
    }

    @Test
    fun `message without content falls back to plain message field`() {
        val mapped = EventMapper.map(
            event("""{"id":"e4","kind":"MessageEvent","source":"agent","message":"fallback"}"""),
        ) as EventMapper.Mapped.Message
        assertEquals("fallback", mapped.text)
    }
}
