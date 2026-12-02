package app.dung30s.ai

import app.dung30s.common.Json
import com.anthropic.models.messages.Message
import java.net.URI

/** One line under a step: a search result, a picked article, a filter decision. `ok` null = neutral. */
data class TraceItem(val label: String, val url: String? = null, val note: String? = null, val ok: Boolean? = null)

/**
 * One step of a research run, in the order it happened.
 * kind: guard, context, turn, think, say, search, code, fetch, save, blocked, filter, draft, feed, done, error.
 * t: ms since the run started; ms: how long the step took (null while it is still running).
 */
data class TraceStep(
  val t: Long,
  val kind: String,
  val title: String,
  val tool: String? = null,
  val text: String? = null,
  val items: List<TraceItem> = emptyList(),
  val ms: Long? = null,
)

/**
 * What the research agent thought and which tools it used, step by step, for the admin "Nghiên cứu" tab.
 * Every change is handed to [save] so a running run can be watched live. Sizes are capped: the whole trace stays small.
 */
class ResearchTrace(private val save: (String) -> Unit = {}) {
  private val start = System.currentTimeMillis()
  private val steps = mutableListOf<TraceStep>()

  fun list(): List<TraceStep> = synchronized(steps) { steps.toList() }
  fun json(): String = Json.write(list())
  private fun now() = System.currentTimeMillis() - start

  /** Adds a step and returns its index (to finish it later with [finish]). */
  fun add(kind: String, title: String, tool: String? = null, text: String? = null, items: List<TraceItem> = emptyList(), done: Boolean = true): Int {
    val i = synchronized(steps) {
      steps += TraceStep(now(), kind, title.take(200), tool, text?.take(TEXT_CAP), items.take(ITEM_CAP), if (done) 0 else null)
      steps.size - 1
    }
    save(json())
    return i
  }

  /** Marks a step finished (sets its duration), optionally changing its title, text or items. */
  fun finish(i: Int, title: String? = null, text: String? = null, items: List<TraceItem>? = null) {
    synchronized(steps) {
      val s = steps[i]
      steps[i] = s.copy(title = title?.take(200) ?: s.title, text = text?.take(TEXT_CAP) ?: s.text, items = items?.take(ITEM_CAP) ?: s.items, ms = now() - s.t)
    }
    save(json())
  }

  /** Records the content of one model reply: thinking, notes, server tool calls (web search, code) and their results, client tool calls. */
  fun reply(msg: Message) {
    val blocks = Json.read<List<Map<String, Any?>>>(com.anthropic.core.jsonMapper().writeValueAsString(msg.content()))
    synchronized(steps) { steps += blocksToSteps(blocks, now()) }
    save(json())
  }

  companion object {
    const val TEXT_CAP = 1500
    const val ITEM_CAP = 12

    private fun host(url: String?) = url?.let { runCatching { URI(it).host?.removePrefix("www.") }.getOrNull() }

    @Suppress("UNCHECKED_CAST")
    private fun map(v: Any?) = v as? Map<String, Any?> ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    private fun list(v: Any?) = (v as? List<Any?>).orEmpty().map { map(it) }

    private fun str(v: Any?) = (v as? String).orEmpty()

    /**
     * Turns the content blocks of one reply (as JSON maps, the API's own shape) into steps. A tool result is attached
     * to the step of the call it answers (matched by id), so a search shows its query and what came back together.
     */
    fun blocksToSteps(blocks: List<Map<String, Any?>>, t: Long): List<TraceStep> {
      val out = mutableListOf<TraceStep>()
      val byId = mutableMapOf<String, Int>()
      fun attach(id: String, f: (TraceStep) -> TraceStep) { byId[id]?.let { out[it] = f(out[it]) } }
      for (b in blocks) {
        val input = map(b["input"])
        when (str(b["type"])) {
          "thinking" -> str(b["thinking"]).trim().takeIf { it.isNotEmpty() }?.let { out += TraceStep(t, "think", "Suy nghĩ", text = it.take(TEXT_CAP)) }
          "text" -> str(b["text"]).trim().takeIf { it.isNotEmpty() }?.let { out += TraceStep(t, "say", "Ghi chú", text = it.take(TEXT_CAP)) }
          "server_tool_use" -> {
            val name = str(b["name"])
            val step = when (name) {
              "web_search" -> TraceStep(t, "search", str(input["query"]).ifBlank { "Tìm kiếm" }, name)
              "web_fetch" -> TraceStep(t, "fetch", host(str(input["url"])) ?: "Đọc trang", name, items = listOf(TraceItem(str(input["url"]), str(input["url"]))))
              else -> TraceStep(t, "code", "Lọc kết quả bằng code", name, text = (str(input["code"]).ifBlank { str(input["command"]) }).take(800).ifBlank { null })
            }
            byId[str(b["id"])] = out.size
            out += step
          }
          "web_search_tool_result" -> {
            val content = b["content"]
            attach(str(b["tool_use_id"])) { s ->
              if (content is List<*>) {
                val hits = list(content).filter { str(it["type"]) == "web_search_result" }
                s.copy(items = hits.take(ITEM_CAP).map { r -> TraceItem(str(r["title"]).ifBlank { str(r["url"]) }, str(r["url"]), listOfNotNull(host(str(r["url"])), str(r["page_age"]).ifBlank { null }).joinToString(" · ")) },
                  text = "${hits.size} kết quả")
              } else {
                s.copy(text = "Lỗi tìm kiếm: ${str(map(content)["error_code"])}")
              }
            }
          }
          "web_fetch_tool_result" -> attach(str(b["tool_use_id"])) { s ->
            val c = map(b["content"])
            val title = str(map(map(c["content"])["source"])["title"]).ifBlank { str(map(c["content"])["title"]) }
            s.copy(text = if (str(c["type"]).contains("error")) "Lỗi đọc trang: ${str(c["error_code"])}" else title.ifBlank { "Đã đọc trang" })
          }
          "code_execution_tool_result", "bash_code_execution_tool_result", "text_editor_code_execution_tool_result" -> attach(str(b["tool_use_id"])) { s ->
            val c = map(b["content"])
            val outText = str(c["stdout"]).ifBlank { str(c["stderr"]) }.trim()
            if (outText.isEmpty()) s else s.copy(text = listOfNotNull(s.text, "→ " + outText.take(500)).joinToString("\n"))
          }
          "tool_use" -> {
            val name = str(b["name"])
            if (name == "luu_ket_qua") {
              val picks = list(input["bai"])
              out += TraceStep(t, "save", "Chọn ${picks.size} mục", name, items = picks.take(ITEM_CAP).map { p ->
                TraceItem(str(p["tieu_de"]).ifBlank { str(p["url"]) }, str(p["url"]), listOf(if (str(p["loai"]) == "video") "Video" else "Bài báo", str(p["thu_doan"])).filter { it.isNotBlank() }.joinToString(" · "))
              })
            } else {
              out += TraceStep(t, "blocked", "Gọi công cụ không được cấp: $name", name)
            }
          }
        }
      }
      return out
    }
  }
}
