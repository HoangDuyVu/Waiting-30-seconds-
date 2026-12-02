package app.dung30s.check

import app.dung30s.security.InputGuard
import app.dung30s.chat.ChatSessions
import app.dung30s.chat.SessionView
import app.dung30s.chat.TurnNote
import app.dung30s.ai.AdviceWriter
import app.dung30s.ai.Advice
import app.dung30s.ai.AgentStep
import app.dung30s.ai.CheckInput
import app.dung30s.ai.ClaudeGateway
import app.dung30s.ai.InvestigationAgent
import app.dung30s.ai.Investigation
import app.dung30s.common.BadInput
import app.dung30s.common.NotFound
import app.dung30s.common.Redact
import app.dung30s.common.TtlStore
import app.dung30s.history.CheckRecord
import app.dung30s.history.CheckRecordRepository
import app.dung30s.knowledge.CardMatch
import app.dung30s.knowledge.CardView
import app.dung30s.knowledge.CaseStats
import app.dung30s.knowledge.ReactionTest
import app.dung30s.knowledge.ScamCard
import app.dung30s.knowledge.SourceRef
import app.dung30s.ai.ReactionJudge
import app.dung30s.ai.ReactionKind
import app.dung30s.knowledge.ReportLookup
import app.dung30s.profile.ProfileService
import app.dung30s.risk.Evidence
import app.dung30s.risk.LinkReport
import app.dung30s.risk.ProbeQuestion
import app.dung30s.risk.ProbeQuestions
import app.dung30s.risk.RiskScorer
import app.dung30s.risk.Signals
import app.dung30s.risk.RuleDetector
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
  /** How much of this chat session Tofu remembers (compressed). */
  val session: SessionView? = null,
  /** How many answers from earlier in this session count again (their questions are not asked again). */
  val reused: Int = 0,
  /** Not a message to check (a greeting, a random photo, spam): the chat shows [OffTopic.reply] and stops. */
  val offTopic: app.dung30s.risk.OffTopic? = null,
  /** "Is this number a scam?": what the community reported about each number or account, answered without questions. */
  val lookups: List<ReportLookup>? = null,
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
  /** The direct conclusion, built by code from the evidence, the matched card and its checked sources. */
  val verdict: String = "",
  /** Official warnings about the matched scam (checked by hand), newest first. */
  val sources: List<SourceRef> = emptyList(),
  /** People who shared a case of this scam in the last 30 days. */
  val seen: Int = 0,
  /** Messages to send the other person to see how they react, and the note on when that is worth it. */
  val tests: List<ReactionTest> = emptyList(),
  val testNote: String = "",
)

data class ReactionResult(
  val checkId: String,
  val previousLevel: Int,
  val level: Int,
  val label: String,
  val kind: ReactionKind,
  val verdict: String,
  /** Signals found in the other person's reply, each with a quote from it. */
  val newSignals: List<SignalView>,
  val mode: String,
)

private class Session(
  val userId: UUID,
  val chatId: String?,
  /** The message text, for the session note (masked and cut to 80 characters there). */
  val text: String,
  val inv: Investigation,
  val meter: UsageMeter,
  /** Answers given earlier in this chat session (question id -> option id), counted again without asking. */
  val prior: Map<String, String> = emptyMap(),
  var result: CheckResult? = null,
  var evidence: List<Evidence> = emptyList(),
  var card: ScamCard? = null,
  var level: Int = 0,
)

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
  private val guard: InputGuard,
  private val caseStats: CaseStats,
  private val judge: ReactionJudge,
  private val chats: ChatSessions,
  private val reader: app.dung30s.ai.AnswerReader,
  private val reportService: app.dung30s.knowledge.ReportService,
) {
  private val sessions = TtlStore<Session>(Duration.ofMinutes(30))

  fun validate(input: CheckInput) {
    if (input.text.isBlank() && input.images.isEmpty()) throw BadInput("Dán tin nhắn hoặc gửi ảnh chụp màn hình nhé")
    chats.checkMessage(input.text, input.images)
    if (input.images.isNotEmpty() && input.text.isBlank() && !claude.enabled) throw BadInput("Bản chạy thử chưa đọc được ảnh. Hãy dán chữ trong tin nhắn.")
  }

  fun start(userId: UUID, input: CheckInput, chatId: String? = null, onStep: (AgentStep) -> Unit): CheckStart {
    validate(input)
    guard.enforce(userId, "check", input.text)
    // "hi", "aaaaa": answered by code, before any AI call and without using a check of the day.
    // Without the AI a photo is not read, so only its caption counts.
    app.dung30s.risk.OffTopicRules.precheck(input.text, input.images.isNotEmpty() && claude.enabled)?.let {
      return CheckStart(UUID.randomUUID().toString(), "rules", "", emptyList(), emptyList(), emptyList(), null, emptyList(), chats.view(userId, chatId), 0, it)
    }
    if (input.images.isEmpty()) app.dung30s.risk.LookupQuestion.detect(input.text)?.let { found ->
      val lookups = found.map { reportService.lookup(it.value) }
      return CheckStart(UUID.randomUUID().toString(), "rules", "", emptyList(), emptyList(), emptyList(), null, emptyList(), chats.view(userId, chatId), 0, lookups = lookups)
    }
    usage.ensureQuota(userId)
    chats.countTurn(userId, chatId)
    // Earlier messages of this session reach the model only as the compressed memory, never in full.
    val withContext = input.copy(context = chats.context(userId, chatId))
    val meter = UsageMeter()
    val found = agent.investigate(userId, withContext, meter, onStep)
    usage.record(userId, meter, countAction = true)
    found.offTopic?.let {
      return CheckStart(UUID.randomUUID().toString(), found.mode, "", emptyList(), emptyList(), emptyList(), found.transcript, emptyList(), chats.view(userId, chatId), 0, it)
    }
    // A question answered earlier in this chat is never asked again (the model is told so, and code makes sure);
    // its answer still counts. Free places go to the next most useful questions not answered yet.
    val prior = chats.answered(userId, chatId)
    val inv = if (prior.isEmpty()) found else {
      val kept = found.questions.filter { it.id !in prior }
      val more = ProbeQuestions.pick(found.evidence.map { it.code }.toSet(), ProbeQuestions.all.size).filter { q -> q.id !in prior && kept.none { it.id == q.id } }
      found.copy(questions = (kept + more).take(found.questions.size))
    }
    val id = UUID.randomUUID().toString()
    sessions.put(id, Session(userId, chatId, input.text.ifBlank { inv.transcript.orEmpty() }, inv, meter, prior))
    return CheckStart(id, inv.mode, inv.summary, inv.evidence.map { it.view() }, inv.cards.map { it.card.view(it.score) }, inv.questions, inv.transcript, inv.links, chats.view(userId, chatId), prior.size)
  }

  /**
   * [answers]: question id -> option id. Unknown ids are ignored. [typed]: answers written in the user's own words
   * ("Khác…"); a light agent maps each to the option it means, and the option decides the evidence as for a tap.
   */
  fun answer(userId: UUID, checkId: String, answers: Map<String, String>, typed: Map<String, String> = emptyMap()): CheckResult {
    val s = sessions.get(checkId)?.takeIf { it.userId == userId } ?: throw NotFound("Lượt kiểm tra đã hết hạn, hãy kiểm tra lại")
    s.result?.let { return it }
    val inv = s.inv
    // Only questions this check asked and the user did not tap; each typed answer is short.
    val asked = inv.questions.map { it.id }.toSet()
    val own = typed.filterKeys { it in asked && it !in answers }.mapValues { it.value.trim().take(app.dung30s.ai.AnswerReader.MAX_CHARS) }.filterValues { it.isNotBlank() }
    if (own.isNotEmpty()) guard.enforce(userId, "answer", own.values.joinToString("\n"))
    val readMeter = UsageMeter()
    val read = reader.read(own, readMeter)
    if (readMeter.calls.get() > 0) {
      usage.record(userId, readMeter, countAction = false)
      s.meter.add(readMeter.inputTokens.get(), readMeter.outputTokens.get(), readMeter.cachedTokens.get(), readMeter.costMicros.get())
    }
    val now = (answers.filterKeys { it in asked } + read)
    val answerEvidence = (s.prior.filterKeys { it !in now } + now).mapNotNull { (qid, oid) ->
      val q = ProbeQuestions.get(qid) ?: return@mapNotNull null
      val opt = q.options.firstOrNull { it.id == oid } ?: return@mapNotNull null
      val said = own[qid]?.let { "\"${it.take(80)}\"" } ?: if (qid in now) opt.label else "${opt.label} (đã trả lời trước)"
      opt.signal?.let { Evidence(it, "${q.text} → $said", "answer") }
    } + own.values.flatMap { t -> RuleDetector.scan(t).map { it.copy(source = "answer") } }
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

    // Name a scam (and cite its sources) only on a clear match; a loose match would put a wrong warning in the verdict.
    val bestCard = CardMatch.clear(inv.cards)?.card?.takeIf { risk.level >= 2 }
    // The advice call is part of the same daily action: its tokens are recorded, the action count is not.
    val adviceMeter = UsageMeter()
    val adv = advice.write(risk, evidence, bestCard, profiles.contextLine(userId), adviceMeter)
    if (adviceMeter.calls.get() > 0) {
      usage.record(userId, adviceMeter, countAction = false)
      s.meter.add(adviceMeter.inputTokens.get(), adviceMeter.outputTokens.get(), adviceMeter.cachedTokens.get())
    }

    // The card behind the verdict: the best match when the message looks risky (its sources are the evidence shown).
    val card = bestCard
    // "N người gặp": other people whose message matched the same scam in the last 30 days (their checks, or the
    // anonymized cases they chose to share), counted per person; nothing about them is shown.
    val seen = card?.let {
      val since = java.time.Instant.now().minus(CaseStats.WINDOW_DAYS.toLong(), java.time.temporal.ChronoUnit.DAYS)
      maxOf(caseStats.recentByCard()[it.id] ?: 0, records.countOtherUsersByCardSince(it.id, since, userId).toInt())
    } ?: 0
    val result = CheckResult(
      checkId, risk.level, risk.label, risk.points, risk.decisive,
      evidence.sortedBy { Signals.get(it.code)?.group?.ordinal ?: 9 }.map { it.view() },
      // A matched scam card is only shown when the message itself looks risky.
      inv.cards.filter { it.card.id == bestCard?.id }.map { it.card.view(it.score).copy(sources = it.card.sources, tests = it.card.tests) }, adv, safetyNet, inv.links, inv.reportHits, inv.mode,
      UsageReport(s.meter.inputTokens.get(), s.meter.outputTokens.get(), s.meter.calls.get(), s.meter.costMicros.get() / 1_000_000.0),
      inv.rejectedQuotes,
      verdict = Verdicts.of(risk, evidence, card, seen),
      sources = card?.sources.orEmpty().sortedByDescending { it.date ?: "" },
      seen = seen,
      tests = Verdicts.tests(card, risk.codes),
      testNote = Verdicts.testNote(risk),
    )
    records.save(
      CheckRecord(
        userId = userId, kind = "check", level = risk.level, score = risk.points,
        signalCodes = risk.codes.joinToString(","), cardId = bestCard?.id,
        title = bestCard?.group ?: if (risk.level == 1) "Tin nhắn chưa rõ dấu hiệu" else "Tin nhắn đáng ngờ",
        inputTokens = s.meter.inputTokens.get(), outputTokens = s.meter.outputTokens.get(),
        resultJson = app.dung30s.common.Json.write(storable(result)),
      ),
    )
    s.result = result
    s.evidence = evidence
    s.card = card
    s.level = risk.level
    chats.rememberAnswers(userId, s.chatId, now)
    chats.remember(userId, s.chatId, TurnNote("check", risk.label, card?.title, evidence.mapNotNull { Signals.get(it.code)?.name }, s.text, risk.level))
    pets.awardCheck(userId, checkId)
    return result
  }

  /**
   * "Thử phản ứng": the user sent the other person a test message and pastes their reply. The reaction judge quotes
   * what the reply shows; the level is recomputed by code from all evidence. A cooperative reply may lower
   * "Đáng ngờ" to the lowest level only when nothing decisive was ever seen; it never lowers "Rất nguy hiểm".
   */
  fun react(userId: UUID, checkId: String, test: String, reply: String): ReactionResult {
    val s = sessions.get(checkId)?.takeIf { it.userId == userId && it.result != null } ?: throw NotFound("Lượt kiểm tra đã hết hạn, hãy kiểm tra lại")
    if (reply.isBlank()) throw BadInput("Dán câu trả lời của họ vào nhé")
    chats.checkMessage(reply)
    guard.enforce(userId, "reaction", reply)
    chats.countTurn(userId, s.chatId)
    val meter = UsageMeter()
    val r = judge.judge(test, reply, s.card?.title, meter)
    if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)
    val before = s.level
    val all = (s.evidence + r.evidence).distinctBy { it.code }
    var risk = RiskScorer.score(all)
    // Avoid a wrong conclusion: a clear "yes, verify me" with nothing new lowers the level one step, but only when no
    // decisive (group A) signal was ever seen. "Rất nguy hiểm" built on a decisive signal is never lowered.
    val lowered = r.kind == ReactionKind.COOPERATIVE && r.evidence.isEmpty() && risk.level >= 2 && risk.decisive.isEmpty()
    if (lowered) risk = risk.copy(level = risk.level - 1)
    s.evidence = all
    s.level = risk.level
    val verdict = when {
      lowered -> "Họ hợp tác, chưa thấy dấu hiệu mới: hạ một mức. Vẫn tự xác minh trước khi chuyển."
      r.kind == ReactionKind.COOPERATIVE && risk.decisive.isNotEmpty() -> "Họ đồng ý, nhưng tin đầu đã có dấu hiệu nặng: giữ mức."
      else -> r.explanation
    }
    chats.remember(userId, s.chatId, TurnNote("reaction", risk.label, s.card?.title, r.evidence.mapNotNull { Signals.get(it.code)?.name }, reply, risk.level))
    return ReactionResult(checkId, before, risk.level, risk.label, r.kind, verdict, r.evidence.map { it.view() }, r.mode)
  }

  /** What the history keeps of a result: quotes with long numbers masked, links as their domain, never the message. */
  fun storable(r: CheckResult): CheckResult = r.copy(
    signals = r.signals.map { it.copy(quote = Redact.keepMoney(it.quote)) },
    links = r.links.map { it.copy(url = it.host) },
    reports = r.reports.map { it.copy(value = Redact.text(it.value)) },
  )

  fun result(userId: UUID, checkId: String): CheckResult =
    sessions.get(checkId)?.takeIf { it.userId == userId }?.result ?: throw NotFound("Không tìm thấy kết quả")
}
