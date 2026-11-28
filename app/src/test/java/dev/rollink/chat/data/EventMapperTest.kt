package dev.rollink.chat.data

import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `reasoning content becomes thinking instead of a message`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"t1","kind":"MessageEvent","source":"agent","timestamp":"2026-11-24T10:00:00Z",
                 "llm_message":{"role":"assistant","content":[],
                                "reasoning_content":"Saya periksa berkas dulu."}}
                """.trimIndent(),
            ),
        )
        assertTrue(mapped is EventMapper.Mapped.Thinking)
        val thinking = mapped as EventMapper.Mapped.Thinking
        assertEquals("Saya periksa berkas dulu.", thinking.text)
        assertEquals("t1", thinking.id)
    }

    @Test
    fun `thinking blocks are joined in order`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"t2","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[],
                                "thinking_blocks":[{"type":"thinking","thinking":"langkah satu"},
                                                   {"type":"thinking","thinking":"langkah dua"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Thinking
        assertEquals("langkah satu\nlangkah dua", mapped.text)
    }

    @Test
    fun `a content part typed thinking is reasoning too`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"t3","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"thinking","thinking":"menimbang opsi"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Thinking
        assertEquals("menimbang opsi", mapped.text)
    }

    @Test
    fun `an event with an answer and reasoning keeps both`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"m9","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text","text":"Selesai."}],
                                "reasoning_content":"sudah selesai"}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Selesai.", mapped.text)
        assertEquals("sudah selesai", mapped.reasoning)
    }

    @Test
    fun `task tracker action becomes a structured task list`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"tt1","kind":"ActionEvent","tool_name":"task_tracker",
                 "action":{"command":"plan","task_list":[
                   {"title":"Riset","status":"done","notes":"selesai"},
                   {"title":"Implementasi","status":"in_progress"},
                   {"title":"Rilis","status":"todo"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.TaskList
        assertEquals(3, mapped.tasks.size)
        assertEquals("Riset", mapped.tasks[0].title)
        assertEquals("Implementasi", mapped.tasks[1].title)
        assertEquals(dev.rollink.chat.domain.AgentTaskStatus.DONE, mapped.tasks[0].status)
        assertEquals(dev.rollink.chat.domain.AgentTaskStatus.IN_PROGRESS, mapped.tasks[1].status)
        assertEquals(dev.rollink.chat.domain.AgentTaskStatus.TODO, mapped.tasks[2].status)
    }

    @Test
    fun `task tracker without a task list stays an activity`() {
        val mapped = EventMapper.map(
            event("""{"id":"tt2","kind":"ActionEvent","tool_name":"task_tracker","summary":"melihat rencana"}"""),
        ) as EventMapper.Mapped.Activity
        assertEquals("melihat rencana", mapped.label)
    }

    @Test
    fun `a payload with only the top level message field is still a message`() {
        val mapped = EventMapper.map(
            event("""{"id":"m7","kind":"MessageEvent","source":"agent","message":"teks lama"}"""),
        ) as EventMapper.Mapped.Message
        assertEquals("teks lama", mapped.text)
    }

    @Test
    fun `action event becomes an activity label from summary`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"a1","kind":"ActionEvent","tool_name":"terminal","summary":"menjalankan tes"}""",
            ),
        ) as EventMapper.Mapped.Activity
        assertEquals("menjalankan tes", mapped.label)
        assertEquals("terminal", mapped.detail)
    }

    @Test
    fun `action event falls back to tool name`() {
        val mapped = EventMapper.map(
            event("""{"id":"a2","kind":"ActionEvent","tool_name":"file_editor"}"""),
        ) as EventMapper.Mapped.Activity
        assertEquals("file_editor", mapped.label)
        assertEquals("", mapped.detail)
    }

    @Test
    fun `action event exposes a redacted command snippet`() {
        val mapped = EventMapper.map(
            event(
                """{"id":"a3","kind":"ActionEvent","tool_name":"terminal","summary":"menjalankan tes",""" +
                    """"action":{"command":"curl -H 'Authorization: Bearer abcdef123456' https://example.com"}}""",
            ),
        ) as EventMapper.Mapped.Activity
        assertEquals("menjalankan tes", mapped.label)
        assertTrue(mapped.detail.contains("curl"))
        assertTrue(mapped.detail.contains("[redacted]"))
        assertFalse(mapped.detail.contains("abcdef123456"))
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

    @Test
    fun `markdown image becomes an image and leaves the text`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"md1","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"Lihat ![shot](https://example.com/a.png) selesai"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(listOf("https://example.com/a.png"), mapped.images)
        assertEquals(false, mapped.text.contains("!["))
        assertTrue(mapped.text.contains("selesai"))
    }

    @Test
    fun `image parts are kept even when the message has no text`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"img1","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"image","image_urls":["data:image/png;base64,AAAA"]}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("", mapped.text)
        assertEquals(listOf("data:image/png;base64,AAAA"), mapped.images)
    }

    @Test
    fun `observation screenshots become visible image messages`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"obs1","kind":"ObservationEvent","source":"environment",
                 "observation":{"content":[{"type":"image","image_urls":["https://example.com/shot.png"]}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(listOf("https://example.com/shot.png"), mapped.images)
        assertEquals("", mapped.text)
        assertEquals(false, mapped.mine)
    }

    @Test
    fun `observation text with a markdown image is not a chat message`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"obs2","kind":"ObservationEvent","source":"environment",
                 "observation":{"content":[{"type":"text","text":
                   "===== PR #6\n[![badge](https://example.com/badge.svg)]\nBUILD FAILED"}]}}
                """.trimIndent(),
            ),
        )
        assertEquals(EventMapper.Mapped.Ignored, mapped)
    }

    @Test
    fun `observation text and image part keeps only the image`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"obs3","kind":"ObservationEvent","source":"environment",
                 "observation":{"content":[
                   {"type":"text","text":"terminal output that must stay out of the transcript"},
                   {"type":"image","image_urls":["https://example.com/shot.png"]}
                 ]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("", mapped.text)
        assertEquals(listOf("https://example.com/shot.png"), mapped.images)
    }

    @Test
    fun `an html only message is ignored`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h1","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"<!DOCTYPE html>\n<!-- kosong -->\n<html><body></body></html>"}]}}
                """.trimIndent(),
            ),
        )
        assertEquals(EventMapper.Mapped.Ignored, mapped)
    }

    @Test
    fun `html block tags and wrapper closing tags are stripped from the text`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h2","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"<div><p>Hasil halaman</p></div>\n</webpage_content>\n</content>"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Hasil halaman", mapped.text)
    }

    @Test
    fun `script and style bodies are dropped with their tags`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h3","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"<style>p{color:red}</style><script>alert(1)</script>Teks bersih"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Teks bersih", mapped.text)
    }

    @Test
    fun `a line break tag becomes a newline`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h4","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text","text":"baris satu<br>baris dua"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("baris satu\nbaris dua", mapped.text)
    }

    @Test
    fun `html images become attachments in every quote style`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h5","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text","text":"Lihat <img src=\"https://e/a.png\" alt=\"a\"> dan <img data-src='https://e/b.png'/> serta <img src=https://e/c.png> selesai"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(
            setOf("https://e/a.png", "https://e/b.png", "https://e/c.png"),
            mapped.images.toSet(),
        )
        assertFalse(mapped.text.contains("<img"))
        assertTrue(mapped.text.contains("Lihat"))
        assertTrue(mapped.text.contains("selesai"))
    }

    @Test
    fun `html and markdown images are both kept`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h6","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"![md](https://e/m.png) <img src=\"https://e/h.png\"> selesai"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(setOf("https://e/m.png", "https://e/h.png"), mapped.images.toSet())
        assertFalse(mapped.text.contains("!["))
        assertFalse(mapped.text.contains("<img"))
    }

    @Test
    fun `common html entities are decoded`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h7","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"A &amp; B &lt;tag&gt; &quot;kutip&quot; &#39;x&#39;&nbsp;akhir"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("A & B <tag> \"kutip\" 'x' akhir", mapped.text)
    }

    @Test
    fun `plain angle brackets that are not tags survive`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h8","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text","text":"Jika 1 < 2 dan 3 > 2 maka benar"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Jika 1 < 2 dan 3 > 2 maka benar", mapped.text)
    }

    @Test
    fun `fenced code keeps its tags and entities`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h9","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"Contoh:\n```\n<div>&amp;</div>\n```\nselesai"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertTrue("code sample must survive: ${mapped.text}", mapped.text.contains("<div>&amp;</div>"))
        assertTrue(mapped.text.contains("selesai"))
    }

    @Test
    fun `the deferred data source wins over a placeholder`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h11","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text",
                   "text":"<img src=\"data:image/gif;base64,R0lGOD\" data-src=\"https://e/real.png\">"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals(listOf("https://e/real.png"), mapped.images)
    }

    @Test
    fun `an html image without any text still becomes a message`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"h10","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":[{"type":"text","text":"<img src=\"https://e/only.png\">"}]}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("", mapped.text)
        assertEquals(listOf("https://e/only.png"), mapped.images)
    }

    @Test
    fun `a reply whose content is a plain string is still a message`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"s10","kind":"MessageEvent","source":"agent","timestamp":"2026-11-27T09:00:00Z",
                 "llm_message":{"role":"assistant","content":"Jawaban akhir."}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Jawaban akhir.", mapped.text)
        assertEquals(false, mapped.mine)
    }

    @Test
    fun `a reply whose text sits at the event root is still a message`() {
        val fromText = EventMapper.map(
            event("""{"id":"s11","kind":"MessageEvent","source":"agent","text":"Jawaban akar"}"""),
        ) as EventMapper.Mapped.Message
        assertEquals("Jawaban akar", fromText.text)
        val fromContent = EventMapper.map(
            event("""{"id":"s12","kind":"MessageEvent","source":"agent","content":"Jawaban isi"}"""),
        ) as EventMapper.Mapped.Message
        assertEquals("Jawaban isi", fromContent.text)
    }

    @Test
    fun `extended content text parts are the answer`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"s13","kind":"MessageEvent","source":"agent",
                 "llm_message":{"role":"assistant","content":[]},
                 "extended_content":[{"type":"text","text":"Jawaban "},{"type":"text","text":"akhir."}]}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Message
        assertEquals("Jawaban akhir.", mapped.text)
    }

    @Test
    fun `reasoning alone with an empty string content stays thinking`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"s14","kind":"MessageEvent","source":"agent",
                 "llm_message":{"content":"","reasoning_content":"Saya menimbang."},"extended_content":[]}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Thinking
        assertEquals("Saya menimbang.", mapped.text)
    }

    @Test
    fun `an action followed by a string content reply yields a message`() {
        val activity = EventMapper.map(
            event(
                """{"id":"a9","kind":"ActionEvent","tool_name":"terminal","summary":"Push wave 1 main to origin"}""",
            ),
        )
        assertTrue(activity is EventMapper.Mapped.Activity)
        val reply = EventMapper.map(
            event(
                """
                {"id":"s15","kind":"MessageEvent","source":"agent","timestamp":"2026-11-27T09:00:01Z",
                 "llm_message":{"role":"assistant","content":"Wave 1 sudah terkirim."}}
                """.trimIndent(),
            ),
        )
        assertTrue("the final reply must map to a message, was $reply", reply is EventMapper.Mapped.Message)
        assertEquals("Wave 1 sudah terkirim.", (reply as EventMapper.Mapped.Message).text)
    }

    @Test
    fun `stats update carries the largest context window and per turn usage`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"s3","kind":"ConversationStateUpdateEvent","key":"stats",
                 "value":{"usage_to_metrics":{
                   "agent":{"accumulated_token_usage":{"context_window":1000000,"per_turn_token":213400}},
                   "condenser":{"accumulated_token_usage":{"context_window":800000,"per_turn_token":120000}}
                 }}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Status
        assertEquals(1_000_000, mapped.contextWindow)
        assertEquals(213_400, mapped.perTurnToken)
    }

    @Test
    fun `full state carries both execution status and context usage`() {
        val mapped = EventMapper.map(
            event(
                """
                {"id":"s4","kind":"ConversationStateUpdateEvent","key":"full_state",
                 "value":{"execution_status":"running","stats":{"usage_to_metrics":{
                   "agent":{"accumulated_token_usage":{"context_window":200000,"per_turn_token":50000}}
                 }}}}
                """.trimIndent(),
            ),
        ) as EventMapper.Mapped.Status
        assertEquals("running", mapped.label)
        assertEquals(200_000, mapped.contextWindow)
        assertEquals(50_000, mapped.perTurnToken)
    }
}
