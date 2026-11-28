package app.dung30s.check

import app.dung30s.ai.AdviceWriter
import app.dung30s.ai.Advice
import app.dung30s.ai.AgentStep
import app.dung30s.ai.CheckInput
import app.dung30s.ai.ClaudeGateway
import app.dung30s.ai.InvestigationAgent
import app.dung30s.ai.Investigation
import app.dung30s.common.BadInput
import app.dung30s.common.NotFound
import app.dung30s.common.TtlStore
import app.dung30s.history.CheckRecord
import app.dung30s.history.CheckRecordRepository
import app.dung30s.knowledge.CardView
import app.dung30s.knowledge.ReportLookup
import app.dung30s.profile.ProfileService
import app.dung30s.risk.Evidence
import app.dung30s.risk.LinkReport
import app.dung30s.risk.ProbeQuestion
import app.dung30s.risk.ProbeQuestions
import app.dung30s.risk.RiskScorer
import app.dung30s.risk.Signals
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.UUID

data class SignalView(val code: String, val group: String, val name: String, val quote: String, val source: String, val note: String?)

fun Evidence.view(): SignalView {
  val s = Signals.get(code)
  return SignalView(code, s?.group?.name ?: "C", s?.name ?: code, quote, source, note)
}

data class CheckStart(
  val checkId: String,
  val mode: String,
  val summary: String,
  val evidence: List<SignalView>,
  val cards: List<CardView>,
  val questions: List<ProbeQuestion>,
  val transcript: String?,
  val links: List<LinkReport>,
)

data class UsageReport(val inputTokens: Long, val outputTokens: Long, val llmCalls: Int, val costUsd: Double)

data class CheckResult(
  val checkId: String,
  val level: Int,
  val label: String,
  val points: Int,
  val decisive: List<String>,
  val signals: List<SignalView>,
  val cards: List<CardView>,
  val advice: Advice,
  /** Set when the rule detector saw a decisive signal the model did not confirm. */
  val safetyNet: String?,
  val links: List<LinkReport>,
  val reports: List<ReportLookup>,
  val mode: String,
  val usage: UsageReport,
  val rejectedQuotes: Int,
)

private class Session(val userId: UUID, val inv: Investigation, val meter: UsageMeter, var result: CheckResult? = null)

/**
 * A check has two phases: the agent investigates and picks probe questions (streamed), then the user
 * answers and code computes the level. The message text is held in memory between the phases only.
 */
@Service
class CheckService(
  private val agent: InvestigationAgent,
  private val advice: AdviceWriter,
  private val usage: UsageService,
  private val profiles: ProfileService,
  private val records: CheckRecordRepository,
  private val claude: ClaudeGateway,
  private val pets: app.dung30s.pet.PetService,
) {
  private val sessions = TtlStore<Session>(Duration.ofMinutes(30))

  fun validate(input: CheckInput) {
    if (input.text.isBlank() && input.imageBase64 == null) throw BadInput("Dán tin nhắn hoặc gửi ảnh chụp màn hình nhé")
    if (input.text.length > 8000) throw BadInput("Tin nhắn quá dài, hãy dán phần quan trọng nhất")
    if (input.imageBase64 != null && input.imageBase64.length > 7_000_000) throw BadInput("Ảnh quá lớn (tối đa khoảng 5MB)")
    if (input.imageBase64 != null && input.text.isBlank() && !claude.enabled) throw BadInput("Bản chạy thử chưa đọc được ảnh. Hãy dán chữ trong tin nhắn.")
  }

  fun start(userId: UUID, input: CheckInput, onStep: (AgentStep) -> Unit): CheckStart {
    validate(input)
    usage.ensureQuota(userId)
    val meter = UsageMeter()
    val inv = agent.investigate(userId, input, meter, onStep)
    usage.record(userId, meter, countAction = true)
    val id = UUID.randomUUID().toString()
    sessions.put(id, Session(userId, inv, meter))
    return CheckStart(id, inv.mode, inv.summary, inv.evidence.map { it.view() }, inv.cards.map { it.card.view(it.score) }, inv.questions, inv.transcript, inv.links)
  }

  /** [answers]: question id -> option id. Unknown ids are ignored. */
  fun answer(userId: UUID, checkId: String, answers: Map<String, String>): CheckResult {
    val s = sessions.get(checkId)?.takeIf { it.userId == userId } ?: throw NotFound("Lượt kiểm tra đã hết hạn, hãy kiểm tra lại")
    s.result?.let { return it }
    val inv = s.inv
    val answerEvidence = answers.mapNotNull { (qid, oid) ->
      val q = ProbeQuestions.get(qid) ?: return@mapNotNull null
      val opt = q.options.firstOrNull { it.id == oid } ?: return@mapNotNull null
      opt.signal?.let { Evidence(it, "${q.text} → ${opt.label}", "answer") }
    }
    val evidence = (inv.evidence + answerEvidence).distinctBy { it.code }
    var risk = RiskScorer.score(evidence)

    // Safety net: missing a real scam is the worst error. If the model did not confirm a decisive signal
    // the rules saw, the result is never shown below "Đáng ngờ".
    var safetyNet: String? = null
    val missedDecisive = inv.ruleEvidence.filter { Signals.get(it.code)?.group?.name == "A" && evidence.none { e -> e.code == it.code } }
    if (inv.mode == "ai" && risk.level == 1 && missedDecisive.isNotEmpty()) {
      risk = risk.copy(level = 2)
      safetyNet = "Bộ dò theo luật thấy \"${Signals.get(missedDecisive.first().code)?.name}\" nhưng AI chưa xác nhận. Vẫn nên kiểm chứng."
    }

    val bestCard = inv.cards.firstOrNull()?.card?.takeIf { risk.level >= 2 }
    // The advice call is part of the same daily action: its tokens are recorded, the action count is not.
    val adviceMeter = UsageMeter()
    val adv = advice.write(risk, evidence, bestCard, profiles.contextLine(userId), adviceMeter)
    if (adviceMeter.calls.get() > 0) {
      usage.record(userId, adviceMeter, countAction = false)
      s.meter.add(adviceMeter.inputTokens.get(), adviceMeter.outputTokens.get(), adviceMeter.cachedTokens.get())
    }

    records.save(
      CheckRecord(
        userId = userId, kind = "check", level = risk.level, score = risk.points,
        signalCodes = risk.codes.joinToString(","), cardId = bestCard?.id,
        title = bestCard?.group ?: if (risk.level == 1) "Tin nhắn chưa rõ dấu hiệu" else "Tin nhắn đáng ngờ",
        inputTokens = s.meter.inputTokens.get(), outputTokens = s.meter.outputTokens.get(),
      ),
    )
    val result = CheckResult(
      checkId, risk.level, risk.label, risk.points, risk.decisive,
      evidence.sortedBy { Signals.get(it.code)?.group?.ordinal ?: 9 }.map { it.view() },
      // A matched scam card is only shown when the message itself looks risky.
      if (risk.level >= 2) inv.cards.map { it.card.view(it.score) } else emptyList(), adv, safetyNet, inv.links, inv.reportHits, inv.mode,
      UsageReport(s.meter.inputTokens.get(), s.meter.outputTokens.get(), s.meter.calls.get(), usage.costMicros(s.meter.inputTokens.get(), s.meter.outputTokens.get()) / 1_000_000.0),
      inv.rejectedQuotes,
    )
    s.result = result
    pets.awardCheck(userId, checkId)
    return result
  }

  fun result(userId: UUID, checkId: String): CheckResult =
    sessions.get(checkId)?.takeIf { it.userId == userId }?.result ?: throw NotFound("Không tìm thấy kết quả")
}
