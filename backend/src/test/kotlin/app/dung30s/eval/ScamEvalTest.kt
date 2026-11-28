package app.dung30s.eval

import app.dung30s.ai.CheckInput
import app.dung30s.ai.InvestigationAgent
import app.dung30s.common.Json
import app.dung30s.risk.Evidence
import app.dung30s.risk.ProbeQuestions
import app.dung30s.risk.RiskScorer
import app.dung30s.usage.UsageMeter
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.core.io.ClassPathResource
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.io.File
import java.util.UUID
import kotlin.test.assertTrue

data class EvalCase(val id: String, val label: String, val text: String, val answers: Map<String, String> = emptyMap())

/**
 * The measurement set (plan section 7): 20 scams rebuilt from publicly reported scripts and 20 ordinary
 * messages that look alike. Runs the real investigation agent, then scores twice: text only, and text plus
 * the probe questions the agent chose (answered with the case's ground truth).
 *
 *   ./gradlew test -Peval                                   rule-based fallback, free
 *   ANTHROPIC_API_KEY=... ./gradlew test -Peval -PevalProvider=anthropic   Claude agent, costs tokens
 *
 * Writes build/eval/report.md.
 */
@SpringBootTest
class ScamEvalTest {
  companion object {
    @JvmStatic
    @DynamicPropertySource
    fun props(r: DynamicPropertyRegistry) {
      r.add("spring.datasource.url") { "jdbc:h2:mem:eval;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH" }
      r.add("app.ai.provider") { System.getProperty("eval.provider", "mock") }
      r.add("server.port") { "0" }
    }
  }

  @Autowired lateinit var agent: InvestigationAgent

  private data class Row(val case: EvalCase, val textLevel: Int, val fullLevel: Int, val codes: List<String>, val asked: List<String>, val card: String?, val tokens: Long, val mode: String, val rejected: Int)

  @Test
  fun evaluate() {
    val cases: List<EvalCase> = ClassPathResource("eval/cases.json").inputStream.use {
      Json.mapper.readValue(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, EvalCase::class.java))
    }
    val user = UUID.randomUUID()
    val rows = cases.map { c ->
      val meter = UsageMeter()
      val inv = agent.investigate(user, CheckInput(c.text), meter) {}
      val textOnly = RiskScorer.score(inv.evidence).level
      val answerEvidence = inv.questions.mapNotNull { q ->
        val chosen = c.answers[q.id]?.let { id -> q.options.firstOrNull { it.id == id } } ?: q.options.first { it.signal == null }
        chosen.signal?.let { Evidence(it, q.text, "answer") }
      }
      val full = RiskScorer.score((inv.evidence + answerEvidence).distinctBy { it.code }).level
      Row(c, textOnly, full, inv.evidence.map { it.code }, inv.questions.map { it.id }, inv.cards.firstOrNull()?.card?.id, meter.inputTokens.get() + meter.outputTokens.get(), inv.mode, inv.rejectedQuotes)
    }

    fun pct(n: Int, d: Int) = if (d == 0) "–" else "%d/%d (%.0f%%)".format(n, d, 100.0 * n / d)
    val scams = rows.filter { it.case.label == "scam" }
    val benign = rows.filter { it.case.label == "benign" }
    val report = buildString {
      appendLine("# Kết quả đo bộ kiểm thử (${rows.first().mode}, ${rows.size} tin nhắn)")
      appendLine()
      appendLine("| Chỉ số | Chỉ đoạn chat | Đoạn chat + câu hỏi dò |")
      appendLine("|---|---|---|")
      appendLine("| Vụ lừa được xếp \"Đáng ngờ\" trở lên | ${pct(scams.count { it.textLevel >= 2 }, scams.size)} | ${pct(scams.count { it.fullLevel >= 2 }, scams.size)} |")
      appendLine("| Vụ lừa xếp \"Rất nguy hiểm\" | ${pct(scams.count { it.textLevel == 3 }, scams.size)} | ${pct(scams.count { it.fullLevel == 3 }, scams.size)} |")
      appendLine("| **Vụ lừa bị xếp mức thấp (bỏ sót)** | ${pct(scams.count { it.textLevel == 1 }, scams.size)} | ${pct(scams.count { it.fullLevel == 1 }, scams.size)} |")
      appendLine("| Tin bình thường bị báo nhầm (Đáng ngờ trở lên) | ${pct(benign.count { it.textLevel >= 2 }, benign.size)} | ${pct(benign.count { it.fullLevel >= 2 }, benign.size)} |")
      appendLine()
      appendLine("Token trung bình mỗi lượt điều tra: ${rows.sumOf { it.tokens } / rows.size}. Câu trích bị hệ thống từ chối: ${rows.sumOf { it.rejected }}.")
      appendLine()
      appendLine("| id | nhãn | mức (chat) | mức (+hỏi) | dấu hiệu | câu hỏi | thẻ |")
      appendLine("|---|---|---|---|---|---|---|")
      rows.forEach { r -> appendLine("| ${r.case.id} | ${r.case.label} | ${r.textLevel} | ${r.fullLevel} | ${r.codes.joinToString()} | ${r.asked.joinToString()} | ${r.card ?: ""} |") }
    }
    File("build/eval").mkdirs()
    File("build/eval/report.md").writeText(report)
    println(report)

    // Guardrail for the free rule-based mode: it must keep catching most scams.
    assertTrue(scams.count { it.fullLevel >= 2 } >= scams.size * 0.8, "Rule-based mode catches too few scams")
  }
}
