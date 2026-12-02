package app.dung30s.ai

import app.dung30s.common.Json
import com.anthropic.core.jsonMapper
import com.anthropic.models.messages.Message
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ResearchTraceTest {
  // One reply in the API's own shape: thinking, a web search and its results, a code filter step, a note, the save call.
  private val reply = """
  {
    "id": "msg_1", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
    "stop_reason": "tool_use", "stop_sequence": null,
    "usage": { "input_tokens": 1200, "output_tokens": 300, "cache_read_input_tokens": 800, "cache_creation_input_tokens": 0 },
    "content": [
      { "type": "thinking", "thinking": "Kho đã có chiêu việc làm online. Tìm chiêu mới về giả danh điện lực.", "signature": "sig" },
      { "type": "server_tool_use", "id": "srv_1", "name": "web_search", "input": { "query": "cảnh báo lừa đảo giả danh điện lực" } },
      { "type": "web_search_tool_result", "tool_use_id": "srv_1", "content": [
        { "type": "web_search_result", "url": "https://www.bocongan.gov.vn/canh-bao-dien-luc", "title": "Cảnh báo giả danh điện lực", "page_age": "2 days ago", "encrypted_content": "x" },
        { "type": "web_search_result", "url": "https://vnexpress.net/lua-dao-dien-luc", "title": "Lừa đảo nhắn tin tiền điện", "encrypted_content": "y" }
      ] },
      { "type": "server_tool_use", "id": "srv_2", "name": "web_search", "input": { "query": "lừa đảo mới" } },
      { "type": "web_search_tool_result", "tool_use_id": "srv_2", "content": { "type": "web_search_tool_result_error", "error_code": "max_uses_exceeded" } },
      { "type": "text", "text": "Đã có hai bài phù hợp." },
      { "type": "tool_use", "id": "tu_1", "name": "luu_ket_qua", "input": { "bai": [
        { "url": "https://www.bocongan.gov.vn/canh-bao-dien-luc", "tieu_de": "Cảnh báo giả danh điện lực", "thu_doan": "Nhắn tin đòi tiền điện", "loai": "bai_bao", "ngay": "2026-11-30" },
        { "url": "https://www.youtube.com/watch?v=abc", "tieu_de": "Video cảnh báo", "thu_doan": "Giả công an gọi video", "loai": "video", "ngay": "" }
      ] } }
    ]
  }
  """.trimIndent()

  @Test
  fun `a reply becomes thinking, searches with their results, a note and the save call`() {
    val msg = jsonMapper().readValue(reply, Message::class.java)
    var saved = ""
    val trace = ResearchTrace { saved = it }
    trace.reply(msg)
    val steps = trace.list()
    assertEquals(listOf("think", "search", "search", "say", "save"), steps.map { it.kind })

    assertTrue(steps[0].text!!.contains("giả danh điện lực"))
    val search = steps[1]
    assertEquals("web_search", search.tool)
    assertEquals("cảnh báo lừa đảo giả danh điện lực", search.title)
    assertEquals("2 kết quả", search.text)
    assertEquals("bocongan.gov.vn · 2 days ago", search.items[0].note)
    assertEquals("Lỗi tìm kiếm: max_uses_exceeded", steps[2].text)

    val save = steps[4]
    assertEquals("luu_ket_qua", save.tool)
    assertEquals("Chọn 2 mục", save.title)
    assertEquals("Video · Giả công an gọi video", save.items[1].note)

    // Each change is handed on as JSON the admin tab can read.
    assertEquals(5, Json.read<List<Map<String, Any?>>>(saved).size)
  }

  @Test
  fun `a code step gets its output, an unknown tool is shown as blocked`() {
    val steps = ResearchTrace.blocksToSteps(
      listOf(
        mapOf("type" to "server_tool_use", "id" to "c1", "name" to "code_execution", "input" to mapOf("code" to "print(len(results))")),
        mapOf("type" to "code_execution_tool_result", "tool_use_id" to "c1", "content" to mapOf("type" to "code_execution_result", "stdout" to "7\n", "stderr" to "", "return_code" to 0)),
        mapOf("type" to "tool_use", "id" to "t9", "name" to "gui_email", "input" to emptyMap<String, Any?>()),
        mapOf("type" to "thinking", "thinking" to ""),
      ),
      0,
    )
    assertEquals(listOf("code", "blocked"), steps.map { it.kind })
    assertEquals("print(len(results))\n→ 7", steps[0].text)
    assertEquals("gui_email", steps[1].tool)
  }

  @Test
  fun `a step started later is finished with its duration`() {
    val trace = ResearchTrace()
    val i = trace.add("draft", "Đọc bài", done = false)
    assertNull(trace.list()[i].ms)
    trace.finish(i, title = "Thẻ nháp: Giả danh điện lực")
    assertEquals("Thẻ nháp: Giả danh điện lực", trace.list()[i].title)
    assertTrue(trace.list()[i].ms!! >= 0)
  }
}
