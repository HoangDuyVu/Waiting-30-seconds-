package app.dung30s.ai

import app.dung30s.common.Json
import app.dung30s.risk.Evidence
import app.dung30s.risk.QuoteVerifier
import app.dung30s.risk.RuleDetector
import app.dung30s.risk.Signals
import app.dung30s.risk.TextFold
import app.dung30s.security.Guard
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

enum class ReactionKind { EVASIVE, PRESSURE, COOPERATIVE, UNCLEAR }

/** How the other person reacted to a test message, with the lines (quoted from their reply) that show it. */
data class Reaction(val kind: ReactionKind, val evidence: List<Evidence>, val explanation: String, val mode: String)

/**
 * "Thử phản ứng": after a check, the user sends the other person a test message (meet in person, call back on an
 * official number, pay on delivery...) and pastes the reply. This agent classifies the reaction and quotes the lines
 * that show it. A refusal to be verified becomes signal B9, pressure becomes B1, secrecy A6; the level is then
 * recomputed by code. Quotes must appear in the reply. Rules decide when Claude is not available.
 */
@Component
class ReactionJudge(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val codes = Signals.all.map { it.code }.filter { it != "R1" }

  private val schema = Tools.objectSchema(
    mapOf(
      "phan_ung" to Tools.str("Phản ứng của họ với câu kiểm chứng", ReactionKind.entries.map { it.name }),
      "dau_hieu" to mapOf(
        "type" to "array",
        "items" to mapOf(
          "type" to "object",
          "properties" to mapOf("ma" to Tools.str("Mã dấu hiệu", codes), "trich_dan" to Tools.str("Chép nguyên văn từ câu trả lời của họ")),
          "required" to listOf("ma", "trich_dan"),
          "additionalProperties" to false,
        ),
      ),
      "giai_thich" to Tools.str("Một câu ngắn, trực tiếp"),
    ),
  )

  fun judge(test: String, reply: String, scamTitle: String?, meter: UsageMeter): Reaction {
    val rules = byRules(reply)
    if (claude.enabled) {
      try {
        val prompt = buildString {
          scamTitle?.let { append("Chiêu nghi ngờ: ").append(it).append("\n") }
          append(Guard.wrap("cau_kiem_chung", test.take(500))).append("\n")
          append(Guard.wrap("cau_tra_loi_cua_ho", reply.take(3000)))
          append(Guard.injectionNote(Guard.inspect(reply)))
        }
        val out = Json.read<Map<String, Any?>>(claude.text(claude.create(claude.base(Prompts.reactionJudge, 1500, claude.effort("low"), schema).addUserMessage(prompt).build(), meter)))
        val kind = runCatching { ReactionKind.valueOf(out["phan_ung"] as String) }.getOrDefault(ReactionKind.UNCLEAR)
        val ev = (out["dau_hieu"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.mapNotNull { m ->
          val code = m["ma"] as? String ?: return@mapNotNull null
          val quote = (m["trich_dan"] as? String)?.trim().orEmpty()
          if (Signals.get(code) == null || !QuoteVerifier.appearsIn(quote, reply)) null else Evidence(code, quote, "reaction")
        }
        // The rule detector still runs as a safety net: a decisive signal in the reply is never dropped.
        val merged = (ev + rules.evidence.filter { r -> Signals.get(r.code)?.group?.name == "A" && ev.none { it.code == r.code } }).distinctBy { it.code }
        val explanation = (out["giai_thich"] as? String)?.trim().orEmpty().ifBlank { rules.explanation }
        return Reaction(if (merged.isNotEmpty() && kind == ReactionKind.COOPERATIVE) ReactionKind.UNCLEAR else kind, merged, explanation, "ai")
      } catch (e: AiUnavailable) {
        log.info("Reaction judge fell back to rules: {}", e.message)
      } catch (e: Exception) {
        log.warn("Reaction judge output unreadable: {}", e.toString())
      }
    }
    return rules
  }

  companion object {
    private fun r(p: String) = Regex(p)

    /** Refuses or dodges verification. Matched on folded text (no tone marks), same length as the reply. */
    val EVASIVE = listOf(
      r("""khong (the |duoc |tien )?(goi|video|gap|den|nghe may|noi chuyen dien thoai)"""),
      r("""dang (ban|o nuoc ngoai|di cong tac|hop|o xa|o que)"""),
      r("""song yeu|mang (yeu|lag|loi)|camera (hong|loi|bi)|mic (hong|loi)"""),
      r("""khong can (gap|den|goi|xac minh|kiem tra|hoi)"""),
      r("""khong co (dia chi|giay phep|chi nhanh|van phong|gian hang)"""),
      r("""chi (lam|nhan|giao dich|ho tro) (online|qua zalo|qua telegram|qua link|chuyen khoan)"""),
      r("""khong (nhan|ho tro|ship) cod|khong cho (xem|kiem tra) hang"""),
      r("""(ban|em|anh|chi) khong tin (minh|toi|em|anh|chi|tao) (a|sao|ha)"""),
    )

    /** Pushes harder: urgency, threats. */
    val PRESSURE = listOf(
      r("""(chuyen|lam|nop|coc) (ngay|luon|gap|lien|truoc)"""),
      r("""khong (kip|con thoi gian)|het (han|suat|phong|hang|thoi gian)|trong (hom nay|\d+ ?(phut|gio|tieng))"""),
      r("""neu khong (thi |se )?(bi |se bi )?(khoa|phat|bat|khoi to|cat|mat|huy)"""),
    )

    /** Agrees to be verified. */
    val COOPERATIVE = listOf(
      r("""(duoc|ok|oke|okay|dong y|vang|da|tat nhien|uh|u)\b[^.!?\n]{0,30}(goi|gap|den|cod|chi nhanh|kiem tra|xac minh|xem phong|xem hang)"""),
      r("""(ban|em|anh|chi) cu (goi|den|kiem tra|xac minh|hoi)"""),
      r("""nhan hang (roi|moi) (tra|thanh toan)|tra (tien )?sau"""),
      r("""(hen|moi) (ban|em|anh|chi) (den|qua|gap)"""),
    )

    /** The words around a match, cut at sentence ends, copied from the original reply (fold keeps positions). */
    private fun quote(reply: String, range: IntRange): String = RuleDetector.sentenceAround(reply, range).take(160)

    fun byRules(reply: String): Reaction {
      val f = TextFold.fold(reply)
      val ev = mutableListOf<Evidence>()
      EVASIVE.firstNotNullOfOrNull { it.find(f) }?.let { ev += Evidence("B9", quote(reply, it.range), "reaction") }
      PRESSURE.firstNotNullOfOrNull { it.find(f) }?.let { ev += Evidence("B1", quote(reply, it.range), "reaction") }
      RuleDetector.scan(reply).forEach { e -> if (ev.none { it.code == e.code }) ev += e.copy(source = "reaction") }
      val cooperative = COOPERATIVE.any { it.containsMatchIn(f) }
      val kind = when {
        ev.any { it.code == "B9" } -> ReactionKind.EVASIVE
        ev.isNotEmpty() -> ReactionKind.PRESSURE
        cooperative -> ReactionKind.COOPERATIVE
        else -> ReactionKind.UNCLEAR
      }
      val explanation = when (kind) {
        ReactionKind.EVASIVE -> "Họ né kiểm chứng. Người thật thường đồng ý ngay khi được hỏi như vậy."
        ReactionKind.PRESSURE -> "Họ giục giã hoặc đe dọa thêm thay vì trả lời câu kiểm chứng."
        ReactionKind.COOPERATIVE -> "Họ đồng ý kiểm chứng. Vẫn chỉ chuyển tiền sau khi tự xác minh qua kênh chính thức."
        ReactionKind.UNCLEAR -> "Câu trả lời chưa cho thấy rõ. Hãy hỏi thẳng lại câu kiểm chứng."
      }
      return Reaction(kind, ev.distinctBy { it.code }, explanation, "rules")
    }
  }
}
