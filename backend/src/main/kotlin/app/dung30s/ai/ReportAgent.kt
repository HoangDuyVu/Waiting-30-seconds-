package app.dung30s.ai

import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.Capability
import app.dung30s.security.Guard
import app.dung30s.security.InputGuard
import app.dung30s.common.Json
import app.dung30s.knowledge.Found
import app.dung30s.knowledge.ReportExtractor
import app.dung30s.knowledge.ReportService
import app.dung30s.knowledge.SavedReport
import app.dung30s.risk.TextFold
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

/** What the agent found in a text, before saving. `total`: how many people already reported it. */
data class ReportCandidate(val kind: String, val value: String, val bank: String?, val total: Int)

data class ExtractResult(val items: List<ReportCandidate>, val note: String?, val mode: String)

/** The chat intake: whether the message was a report, what was saved (each with an id for Undo), and Tofu's reply. */
data class IntakeResult(val isReport: Boolean, val items: List<SavedReport>, val reply: String, val mode: String)

/**
 * Takes scam reports in plain language ("báo giúp số 09xx này, nó lừa mình 2 triệu qua STK 1234 VCB").
 *
 * 1. A cheap rule check decides whether the message is likely a report, so ordinary message checks cost nothing extra.
 * 2. Claude (structured output) confirms the intent and lists each value with its kind, bank and whether it belongs to
 *    the scammer (not the user's own account, not a bank hotline).
 * 3. Code keeps only values that really appear in the message and have a valid format, then saves them.
 *    Without Claude, the offline extractor does step 2.
 * The chat shows every saved item with an Undo button.
 */
@Component
class ReportAgent(
  private val claude: ClaudeGateway,
  private val reports: ReportService,
  private val policy: AgentPolicy,
  private val guard: InputGuard,
) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val intent = Regex(
    """\b(bao cao|bao so|bao stk|bao tk|bao link|bao giup|bao ho|bao luon|to cao|report|scam|bi lua|lua (minh|toi|em|tui|tao|to)|la lua dao|so lua|stk lua|tk lua|link lua|acc lua|ke lua dao (nay|do))\b""",
  )

  private val itemSchema: Map<String, Any> = mapOf(
    "type" to "object",
    "properties" to mapOf(
      "loai" to Tools.str("Loại giá trị", listOf("PHONE", "ACCOUNT", "LINK")),
      "gia_tri" to Tools.str("Chép nguyên văn từ tin nhắn"),
      "ngan_hang" to Tools.str("Ngân hàng hoặc ví đi kèm số tài khoản, hoặc chuỗi rỗng"),
      "cua_ke_lua" to mapOf("type" to "boolean", "description" to "true nếu giá trị thuộc về kẻ lừa"),
    ),
    "required" to listOf("loai", "gia_tri", "ngan_hang", "cua_ke_lua"),
    "additionalProperties" to false,
  )
  private val schema = Tools.objectSchema(
    mapOf(
      "la_bao_cao" to mapOf("type" to "boolean", "description" to "Người dùng có đang báo cáo không"),
      "muc" to mapOf("type" to "array", "items" to itemSchema),
      "tom_tat" to Tools.str("Một câu ngắn về chiêu lừa, hoặc chuỗi rỗng"),
    ),
  )

  fun looksLikeReport(text: String): Boolean = intent.containsMatchIn(TextFold.loose(text))

  /** Report-form helper: finds the values in any pasted text (a bare number, a link, or a whole chat). */
  fun extract(text: String, meter: UsageMeter, useAi: Boolean = true): ExtractResult {
    val (found, note, mode) = find(text, meter, forceReport = true, useAi = useAi)
    return ExtractResult(found.map { ReportCandidate(it.kind, it.value, it.bank, reports.count(it.kind, it.norm)) }, note, mode)
  }

  /** Chat: if the message is a report, saves what it names and returns it for the Undo buttons. */
  /** [force]: the user opened the chat to report (the "Báo số lừa" shortcut), so skip the intent check. */
  fun intake(userId: UUID, text: String, meter: UsageMeter, force: Boolean = false): IntakeResult {
    // Requests aimed at the app itself (SQL, other people's data, secrets) are refused here, before anything runs.
    val verdict = guard.check(userId, "chat", text)
    if (verdict.blocked) return IntakeResult(true, emptyList(), verdict.reply!!, "guard")
    if (text.length > 4000 || (!force && !looksLikeReport(text))) return IntakeResult(false, emptyList(), "", "rules")
    val (found, note, mode, isReport) = find(text, meter, forceReport = force)
    if (!isReport) return IntakeResult(false, emptyList(), "", mode)
    if (found.isEmpty()) {
      return IntakeResult(true, emptyList(), "Bạn gửi giúp Tofu số điện thoại, số tài khoản hoặc link của kẻ lừa nhé, mình lưu vào kho cảnh báo chung.", mode)
    }
    policy.require(AgentId.REPORT_TAKER, Capability.WRITE_OWN_REPORT, userId)
    val saved = found.map { reports.save(userId, it.kind, it.value, it.bank, "chat", note) }
    val others = saved.filter { it.total > 1 }
    val reply = buildString {
      append("Cảm ơn bạn! Tofu đã lưu ${saved.size} mục vào kho cảnh báo chung. ")
      if (others.isNotEmpty()) append("Có ${others.size} mục đã từng bị người khác báo. ")
      append("Ai kiểm tra trúng sẽ được cảnh báo ngay.")
    }
    return IntakeResult(true, saved, reply, mode)
  }

  private data class Quad(val first: List<Found>, val second: String?, val third: String, val fourth: Boolean)

  /** Returns the values, a short note on the trick, the mode, and whether the text is a report. */
  private fun find(text: String, meter: UsageMeter, forceReport: Boolean, useAi: Boolean = true): Quad {
    val offline = ReportExtractor.extract(text)
    // A bare value (one number or link and little else) needs no model.
    val bare = offline.size == 1 && text.trim().length <= offline.first().value.length + 12
    if (claude.enabled && useAi && !bare) {
      try {
        val params = claude.base(Prompts.reportTaker, 1500, claude.effort("low"), schema)
          .addUserMessage(Guard.wrap("tin_nhan", text) + Guard.injectionNote(Guard.inspect(text)))
          .build()
        val out = Json.read<Map<String, Any?>>(claude.text(claude.create(params, meter)))
        val isReport = out["la_bao_cao"] as? Boolean ?: false
        val items = (out["muc"] as? List<*>).orEmpty().mapNotNull { checkItem(it as? Map<*, *>, text) }.distinctBy { it.kind to it.norm }
        val note = (out["tom_tat"] as? String)?.trim()?.takeIf { it.isNotBlank() && !it.any(Char::isDigit) }
        return Quad(items, note, "ai", isReport || forceReport)
      } catch (e: AiUnavailable) {
        log.info("Report intake fell back to rules: {}", e.message)
      } catch (e: Exception) {
        log.warn("Report intake output unreadable: {}", e.toString())
      }
    }
    return Quad(offline.filterNot { ownValue(text, it) }, null, "rules", true)
  }

  /** Keeps a model-listed value only if it belongs to the scammer, is in the message, and has a valid format. */
  private fun checkItem(raw: Map<*, *>?, text: String): Found? {
    if (raw == null || raw["cua_ke_lua"] != true) return null
    val kind = raw["loai"] as? String ?: return null
    val value = (raw["gia_tri"] as? String)?.trim().orEmpty()
    val norm = ReportExtractor.normalize(kind, value) ?: return null
    val inText = if (kind == "LINK") text.lowercase().contains(norm) else text.filter(Char::isDigit).contains(norm.trimStart('0').ifEmpty { norm })
    if (!inText) return null
    val bank = (raw["ngan_hang"] as? String)?.let { b -> ReportExtractor.BANKS.keys.firstOrNull { it.equals(b.trim(), ignoreCase = true) || ReportExtractor.BANKS[it]!!.any { s -> b.trim().equals(s, ignoreCase = true) } } }
    return Found(kind, value, norm, if (kind == "ACCOUNT") bank else null)
  }

  /** Offline guess at the user's own account: "của mình/tôi/em" right after the number. */
  private fun ownValue(text: String, f: Found): Boolean {
    val i = text.indexOf(f.value)
    if (i < 0) return false
    val around = TextFold.loose(text.substring((i - 25).coerceAtLeast(0), (i + f.value.length + 20).coerceAtMost(text.length)))
    return Regex("""\b(cua (minh|toi|em|tui|to)|tk minh|stk minh|tai khoan minh|tu tai khoan)\b""").containsMatchIn(around)
  }
}
