package app.dung30s.ai

import app.dung30s.common.Json
import app.dung30s.risk.ProbeQuestion
import app.dung30s.risk.ProbeQuestions
import app.dung30s.risk.TextFold
import app.dung30s.security.Guard
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Reads the answers a user typed in their own words ("Khác…") to Tofu's probe questions and maps each one to the
 * option it means, or to none. The option, not the model, then decides the evidence, so a typed answer weighs the
 * same as a tapped one. One light call for all typed answers; keyword rules decide when Claude is not available.
 */
@Component
class AnswerReader(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val schema = Tools.objectSchema(
    mapOf(
      "tra_loi" to mapOf(
        "type" to "array",
        "items" to mapOf(
          "type" to "object",
          "properties" to mapOf(
            "cau" to Tools.str("Mã câu hỏi", ProbeQuestions.all.map { it.id }),
            "lua_chon" to Tools.str("Mã lựa chọn khớp với ý người dùng, hoặc none", (ProbeQuestions.all.flatMap { q -> q.options.map { it.id } } + NONE).distinct()),
          ),
          "required" to listOf("cau", "lua_chon"),
          "additionalProperties" to false,
        ),
      ),
    ),
  )

  /** [typed]: question id -> what the user wrote. Returns question id -> option id for the answers that are clear. */
  fun read(typed: Map<String, String>, meter: UsageMeter): Map<String, String> {
    val asked = typed.mapNotNull { (qid, text) -> ProbeQuestions.get(qid)?.let { it to text } }.filter { it.second.isNotBlank() }
    if (asked.isEmpty()) return emptyMap()
    val rules = asked.mapNotNull { (q, t) -> byRules(q, t)?.let { q.id to it } }.toMap()
    if (!claude.enabled) return rules
    try {
      val prompt = asked.joinToString("\n\n") { (q, t) ->
        "Câu ${q.id}: ${q.text}\nLựa chọn: ${q.options.joinToString("; ") { "${it.id} = ${it.label}" }}\n" + Guard.wrap("tra_loi_cua_nguoi_dung", t.take(MAX_CHARS))
      } + asked.joinToString("") { Guard.injectionNote(Guard.inspect(it.second)) }
      val out = Json.read<Map<String, Any?>>(claude.text(claude.create(claude.base(Prompts.answerReader, 400, claude.effort("low"), schema, ClaudeGateway.Tier.FAST).addUserMessage(prompt).build(), meter)))
      val picked = (out["tra_loi"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.mapNotNull { m ->
        val q = asked.firstOrNull { it.first.id == m["cau"] }?.first ?: return@mapNotNull null
        val oid = m["lua_chon"] as? String
        q.options.firstOrNull { it.id == oid }?.let { q.id to it.id }
      }.toMap()
      return picked
    } catch (e: AiUnavailable) {
      log.info("Answer reader fell back to rules: {}", e.message)
    } catch (e: Exception) {
      log.warn("Answer reader output unreadable: {}", e.toString())
    }
    return rules
  }

  companion object {
    const val NONE = "none"
    const val MAX_CHARS = 300

    private fun r(p: String) = Regex(p)

    private val UNSURE = r("""khong (chac|biet|ro|nho|de y)|chua (xem|kiem tra|biet|ro|de y|check)|ko (chac|biet|ro)""")
    private val NO = r("""^(khong|ko|k|hong|chua|no|ko co|khong co)\b|\b(khong|chua|ko) (co|he|tung|bao|noi|doi|giuc|bat|yeu cau|nghe|goi|chuyen|cai|bam|gui)\b""")
    private val YES = r("""^(co|roi|dung|vang|da|u|uh|yes|ok)\b|\b(co|da) (bao|noi|doi|giuc|bat|yeu cau|dang|goi|chuyen|cai|bam|gui)\b|\b(roi|dung vay|dung the)\b""")

    /** Per question: which option a clear "yes", "no" or "not sure" means, plus words that name an option directly. */
    private class Map3(val yes: String?, val no: String?, val unsure: String?, val direct: List<Pair<Regex, String>> = emptyList())

    private val MAPS = mapOf(
      "met" to Map3("yes", "never", "unsure", listOf(r("""chua (tung )?gap|khong quen|nguoi la|chi (quen|noi chuyen) (qua )?(mang|online|zalo|facebook|fb)""") to "never", r("""(da )?gap (roi|nhau)|nguoi (quen|nha|than)|ban (be|than|cung)""") to "yes")),
      "secret" to Map3("yes", "no", null, listOf(r("""(dung|khong duoc|cam) (noi|ke|bao|cho)( (voi|cho))? (ai|gia dinh|nguoi nha|ngan hang|bo me)|giu bi mat|bi mat""") to "yes")),
      "urgent" to Map3("yes", "no", null, listOf(r("""gap|ngay (lap tuc|bay gio)|trong \d+ ?(phut|gio|tieng)|han chot|het han""") to "yes")),
      "oncall" to Map3("yes", "no", null, listOf(r("""dang (nghe|goi|giu may)""") to "yes", r("""(da )?cup may|khong (con )?nghe""") to "no")),
      "app" to Map3("yes", "no", null, listOf(r("""cai (app|ung dung)|bam (vao )?link|chia se man hinh|tai (app|ung dung)""") to "yes")),
      "receiver" to Map3("match", "other", "unknown", listOf(r("""khong khop|ten khac|nguoi khac|lech ten|sai ten|ca nhan""") to "other", r("""(khop|dung|trung) ten|khop""") to "match")),
      "paid" to Map3("more", "no", null, listOf(r("""doi (them|tiep)|chuyen them|chuyen (roi|lan)|da chuyen|mat (tien|roi)""") to "more")),
    )

    /** Keyword reading of one typed answer: an option id, or null when it is not clear. */
    fun byRules(q: ProbeQuestion, text: String): String? {
      val f = TextFold.fold(text).replace(Regex("""\s+"""), " ").trim()
      val m = MAPS[q.id] ?: return null
      // "họ không bảo giữ bí mật": a direct phrase right after "không/chưa" means the opposite, so it is skipped.
      val negated = { range: IntRange -> Regex("""\b(khong|chua|ko|k)\b""").containsMatchIn(f.substring(maxOf(0, range.first - 14), range.first)) }
      val pick = m.direct.firstNotNullOfOrNull { (re, id) -> re.find(f)?.takeUnless { negated(it.range) }?.let { id } }
        ?: when {
          UNSURE.containsMatchIn(f) -> m.unsure
          NO.containsMatchIn(f) -> m.no
          YES.containsMatchIn(f) -> m.yes
          else -> null
        }
      return pick?.takeIf { id -> q.options.any { it.id == id } }
    }
  }
}
