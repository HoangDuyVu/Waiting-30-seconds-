package app.dung30s.ai

import app.dung30s.common.Json
import app.dung30s.knowledge.ScamCard
import app.dung30s.risk.Evidence
import app.dung30s.risk.RiskResult
import app.dung30s.risk.Signals
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

data class Advice(val headline: String, val advice: String, val verifyStep: String, val mode: String)

/**
 * Writes the short advice after the level is computed. One structured-output call at low effort.
 * Grounded: the level is given, the verification step comes from the matched card. Templates otherwise.
 */
@Component
class AdviceWriter(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val schema = Tools.objectSchema(
    mapOf(
      "tieu_de" to Tools.str("Tối đa 8 chữ"),
      "loi_khuyen" to Tools.str("Tối đa 2 câu ngắn"),
      "buoc_kiem_chung" to Tools.str("Một câu, hành động cụ thể"),
    ),
  )

  fun write(risk: RiskResult, evidence: List<Evidence>, card: ScamCard?, profileLine: String?, meter: UsageMeter): Advice {
    if (claude.enabled) {
      try {
        val facts = Json.write(
          mapOf(
            "muc_rui_ro" to risk.label,
            "dau_hieu" to evidence.map { Signals.get(it.code)?.name },
            "the_chieu_tro" to card?.let { mapOf("ten" to it.title, "cach_kiem_chung" to it.verify) },
            "nguoi_dung" to profileLine,
          ),
        )
        val params = claude.base(Prompts.advisor, 1500, claude.effort("low"), schema).addUserMessage(facts).build()
        val out = Json.read<Map<String, String>>(claude.text(claude.create(params, meter)))
        val headline = out["tieu_de"].orEmpty()
        if (headline.isNotBlank() && !headline.contains("an toàn", ignoreCase = true)) {
          return Advice(headline, out["loi_khuyen"].orEmpty(), out["buoc_kiem_chung"].orEmpty().ifBlank { template(risk, card).verifyStep }, "ai")
        }
      } catch (e: AiUnavailable) {
        log.info("Advice fell back to template: {}", e.message)
      } catch (e: Exception) {
        log.warn("Advice output unreadable: {}", e.toString())
      }
    }
    return template(risk, card)
  }

  fun template(risk: RiskResult, card: ScamCard?): Advice {
    val verify = card?.verify ?: "Gọi lại cho người đó hoặc tổ chức đó bằng số bạn đã lưu hay số trên trang chính thức, không dùng số trong tin nhắn."
    return when (risk.level) {
      3 -> Advice("Đừng chuyển tiền", "Tin nhắn có dấu hiệu lừa đảo rõ. Dừng lại và báo người thân ngay.", verify, "template")
      2 -> Advice("Kiểm chứng trước đã", "Có vài điểm đáng ngờ. Làm bước kiểm chứng rồi mới quyết định.", verify, "template")
      else -> Advice("Vẫn nên kiểm chứng", "Chưa thấy dấu hiệu rõ, nhưng điều đó không có nghĩa là an toàn.", verify, "template")
    }
  }
}
