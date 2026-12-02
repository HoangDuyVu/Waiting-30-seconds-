package app.dung30s.ai

import app.dung30s.knowledge.ReportExtractor

import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.Guard
import app.dung30s.common.Json
import app.dung30s.config.AppProperties
import app.dung30s.history.HistoryService
import app.dung30s.knowledge.CardRetriever
import app.dung30s.knowledge.ReportService
import app.dung30s.knowledge.Retrieved
import app.dung30s.profile.ProfileService
import app.dung30s.risk.Evidence
import app.dung30s.risk.LinkChecker
import app.dung30s.risk.ProbeQuestion
import app.dung30s.risk.ProbeQuestions
import app.dung30s.risk.QuoteVerifier
import app.dung30s.risk.RuleDetector
import app.dung30s.risk.Signals
import app.dung30s.usage.UsageMeter
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.MessageParam
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.ToolResultBlockParam
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

/** [context]: the compressed memory of earlier messages in the same chat session (see ChatMemory), or null. */
data class CheckInput(val text: String, val images: List<app.dung30s.chat.ImageIn> = emptyList(), val context: String? = null)

/** One visible step of the agent, streamed to the chat as "Tofu đang …". */
data class AgentStep(val tool: String, val label: String, val detail: String? = null)

data class Investigation(
  /** Evidence accepted by the quote check. */
  val evidence: List<Evidence>,
  /** What the rule detector saw (shown as a hint, used as a safety net). */
  val ruleEvidence: List<Evidence>,
  val cards: List<Retrieved>,
  val questions: List<ProbeQuestion>,
  val summary: String,
  /** Text read from a screenshot, if any. */
  val transcript: String?,
  val links: List<app.dung30s.risk.LinkReport>,
  val reportHits: List<app.dung30s.knowledge.ReportLookup>,
  /** "ai" when Claude ran the loop, "rules" for the fallback. */
  val mode: String,
  val rejectedQuotes: Int,
  val steps: List<AgentStep>,
  /** Set when what was sent is not a message to check (a greeting, a random photo, spam): no questions, no verdict. */
  val offTopic: app.dung30s.risk.OffTopic? = null,
)

/**
 * The investigation agent (plan 6A, agent 1): a manual tool-use loop on the Messages API.
 *
 * Claude chooses which tools to call; our code runs them against our own data (rule detector, scam-card
 * retrieval, link checks, community reports, the user's profile and history). Evidence only counts when
 * its quote is found in the message ([QuoteVerifier]); the level is computed later by code.
 * Bounded by `app.ai.max-agent-steps` model turns. Read-only tools: nothing is sent or paid.
 */
@Component
class InvestigationAgent(
  private val claude: ClaudeGateway,
  private val retriever: CardRetriever,
  private val reports: ReportService,
  private val profiles: ProfileService,
  private val history: HistoryService,
  private val props: AppProperties,
  private val policy: AgentPolicy,
  private val caseStats: app.dung30s.knowledge.CaseStats,
) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val signalCodes = Signals.all.map { it.code }.filter { it != "R1" }
  private val questionIds = ProbeQuestions.all.map { it.id }

  private val tools = listOf(
    Tools.tool("ghi_noi_dung_anh", "Chép lại nguyên văn toàn bộ chữ đọc được trong ảnh chụp màn hình (tin nhắn, tên người gửi, số tài khoản, link). Nhiều ảnh thì ghi lần lượt \"Ảnh 1:\", \"Ảnh 2:\". Gọi trước tiên khi có ảnh.",
      mapOf("noi_dung" to Tools.str("Chữ trong ảnh, giữ nguyên văn, mỗi tin nhắn một dòng"))),
    Tools.tool("quet_dau_hieu", "Chạy bộ dò theo luật trên tin nhắn: trả về các dấu hiệu nghi ngờ kèm câu trích. Là gợi ý, cần tự xác nhận theo ngữ cảnh."),
    Tools.tool("tim_the_chieu_tro", "Tìm trong kho chiêu trò lừa đảo đã được cảnh báo các thẻ giống tin nhắn nhất. Trả về id, tên, các bước, câu nói điển hình, cách kiểm chứng.",
      mapOf("truy_van" to Tools.str("Mô tả ngắn kịch bản nghi ngờ, ví dụ: giả công an bắt chuyển tiền xác minh"))),
    Tools.tool("kiem_tra_link", "Kiểm tra một đường link: rút gọn, tên miền lạ, giả tên tổ chức, đã bị cộng đồng báo cáo chưa.",
      mapOf("url" to Tools.str("Đường link chép từ tin nhắn"))),
    Tools.tool("kiem_tra_tai_khoan", "Tra số tài khoản hoặc số điện thoại trong báo cáo lừa đảo của cộng đồng.",
      mapOf("gia_tri" to Tools.str("Số tài khoản hoặc số điện thoại chép từ tin nhắn"))),
    Tools.tool("xem_ho_so_nguoi_dung", "Xem hồ sơ người dùng (vai trò, nơi ở, kênh chat, mối quan tâm) và các lần kiểm tra trước của họ."),
    Tools.tool("ghi_bang_chung", "Ghi một dấu hiệu có bằng chứng trong tin nhắn. Câu trích phải chép nguyên văn từ tin nhắn hoặc chữ trong ảnh.",
      mapOf(
        "ma_dau_hieu" to Tools.str("Mã dấu hiệu trong bảng", signalCodes),
        "trich_dan" to Tools.str("Câu trích nguyên văn, có thể nối hai đoạn bằng …"),
        "ly_do" to Tools.str("Một câu ngắn vì sao câu trích khớp dấu hiệu"),
      )),
    Tools.tool("khong_lien_quan", "Dùng THAY cho ket_thuc_dieu_tra khi thứ người dùng gửi không phải tin nhắn, cuộc gọi hay giao dịch cần kiểm tra: ảnh không có đoạn chat/tin nhắn/màn hình chuyển tiền/trang web (ảnh thú cưng, phong cảnh, selfie, meme), chỉ chào hỏi hay thử, chữ vô nghĩa, hoặc câu hỏi không dính tới lừa đảo hay chuyển tiền.",
      mapOf(
        "loai" to Tools.str("not_a_message: ảnh không phải tin nhắn hay màn hình giao dịch; greeting: chỉ chào hỏi, thử; spam: chữ vô nghĩa, lặp; off_topic: câu hỏi ngoài phạm vi", app.dung30s.risk.OffTopicRules.KINDS),
        "tra_loi" to Tools.str("Một câu ngắn, thân thiện, xưng Tofu gọi bạn: nói thấy gì và hỏi bạn có gửi nhầm không, mời gửi tin nhắn hoặc ảnh chụp đoạn chat. Không kết luận an toàn."),
      )),
    Tools.tool("ket_thuc_dieu_tra", "Kết thúc điều tra: chọn thẻ chiêu trò giống nhất và câu hỏi dò cần hỏi người dùng.",
      mapOf(
        "the_giong_nhat" to Tools.strArray("Tối đa 3 id thẻ từ tim_the_chieu_tro, giống nhất trước. Rỗng nếu không thẻ nào giống."),
        "cau_hoi" to Tools.strArray("Tối đa 3 id câu hỏi dò mà tin nhắn chưa trả lời", questionIds),
        "tom_tat" to Tools.str("Một câu tóm tắt kịch bản, viết cho người dùng"),
      )),
  )

  fun investigate(userId: UUID, input: CheckInput, meter: UsageMeter, onStep: (AgentStep) -> Unit): Investigation {
    if (claude.enabled) {
      try {
        return runAgent(userId, input, meter, onStep)
      } catch (e: AiUnavailable) {
        log.warn("Investigation agent fell back to rules: {}", e.message)
        onStep(AgentStep("fallback", "Chuyển sang bộ dò dự phòng"))
      }
    }
    return runRules(userId, input, onStep)
  }

  /** Mutable state of one run, shared by the tool handlers. */
  private class Run(val input: CheckInput) {
    var transcript: String? = null
    val evidence = LinkedHashMap<String, Evidence>()
    var ruleEvidence: List<Evidence> = emptyList()
    val cards = LinkedHashMap<String, Retrieved>()
    val links = LinkedHashMap<String, app.dung30s.risk.LinkReport>()
    val reportHits = mutableListOf<app.dung30s.knowledge.ReportLookup>()
    var rejected = 0
    var chosenCards: List<String>? = null
    var chosenQuestions: List<String>? = null
    var summary = ""
    var offTopic: app.dung30s.risk.OffTopic? = null
    val steps = mutableListOf<AgentStep>()
    val fullText: String get() = listOfNotNull(input.text.takeIf { it.isNotBlank() }, transcript).joinToString("\n")
  }

  private fun runAgent(userId: UUID, input: CheckInput, meter: UsageMeter, onStep: (AgentStep) -> Unit): Investigation {
    val run = Run(input)
    val emit = { s: AgentStep -> run.steps += s; onStep(s) }
    val firstTurn = buildList {
      val intro = buildString {
        append("Người dùng nhờ kiểm tra")
        append(
          when {
            input.images.size > 1 -> " ${input.images.size} ảnh chụp màn hình dưới đây (cùng một cuộc trò chuyện)"
            input.images.isNotEmpty() -> " ảnh chụp màn hình dưới đây"
            else -> " tin nhắn dưới đây"
          },
        )
        append(" trước khi chuyển tiền.\n")
        if (input.context != null) {
          // Earlier messages of this session, compressed by code. Context only: evidence must quote the current message.
          append("Tóm tắt các tin trước trong cùng phiên (đã nén, chỉ để hiểu bối cảnh; chỉ ghi bằng chứng từ tin hiện tại):\n")
          append(Guard.wrap("boi_canh_phien", input.context))
          append("\n")
        }
        if (input.text.isNotBlank()) {
          // User text is data: wrapped so it cannot break out of the tag, plus a note if it tries to steer the AI.
          append(Guard.wrap("tin_nhan", input.text.take(6000)))
          append(Guard.injectionNote(Guard.inspect(input.text)))
        }
      }
      input.images.forEach { img ->
        add(ContentBlockParam.ofImage(Base64ImageSource.builder().data(img.data).mediaType(Base64ImageSource.MediaType.of(img.type ?: "image/jpeg")).build()))
      }
      add(ContentBlockParam.ofText(intro))
    }
    val history = mutableListOf(MessageParam.ofUserOfContentBlockParams(firstTurn))
    emit(AgentStep("start", if (input.images.isNotEmpty()) "Đang đọc ${if (input.images.size > 1) "${input.images.size} ảnh" else "ảnh chụp màn hình"}" else "Đang đọc tin nhắn"))

    var finished = false
    var turns = 0
    while (!finished && turns < props.ai.maxAgentSteps) {
      turns++
      // Live status only (not kept in the step list): the model is choosing its next tool, which can take seconds.
      if (turns > 1) onStep(AgentStep("think", "Đang suy nghĩ bước tiếp theo"))
      val params =claude.base(Prompts.investigator, 8000).messages(history).apply { tools.forEach { addTool(it) } }.build()
      val message = claude.create(params, meter)
      history += message.toParam()
      val uses = message.content().mapNotNull { it.toolUse().orElse(null) }
      if (uses.isEmpty() || message.stopReason().orElse(null) != StopReason.TOOL_USE) break
      val results = uses.map { use ->
        // Least privilege: every tool call is checked against this agent's allow-list before it runs.
        val (out, isError) = if (!policy.checkTool(AgentId.INVESTIGATOR, use.name(), userId)) {
          "Công cụ này không được phép cho agent điều tra." to true
        } else try {
          handle(userId, run, use.name(), Tools.input(use._input()), emit) to false
        } catch (e: Exception) {
          ("Lỗi công cụ: ${e.message}") to true
        }
        if (use.name() == "ket_thuc_dieu_tra" || use.name() == "khong_lien_quan") finished = true
        ContentBlockParam.ofToolResult(ToolResultBlockParam.builder().toolUseId(use.id()).content(out).isError(isError).build())
      }
      history += MessageParam.ofUserOfContentBlockParams(results)
    }
    // Off topic only when nothing in it could be a scam: a number, an account, a link or a signal always gets checked.
    val off = run.offTopic?.takeIf { run.evidence.isEmpty() && !app.dung30s.risk.OffTopicRules.mustCheck(run.fullText) }
    if (off != null) {
      return Investigation(emptyList(), emptyList(), emptyList(), emptyList(), "", run.transcript, emptyList(), emptyList(), "ai", run.rejected, run.steps, off)
    }
    if (run.ruleEvidence.isEmpty()) run.ruleEvidence = RuleDetector.scan(run.fullText)
    sweepReports(run.fullText, run.reportHits, run.evidence)

    val chosen = run.chosenCards?.mapNotNull { run.cards[it] }?.takeIf { it.isNotEmpty() }
      ?: retriever.search(run.fullText, run.evidence.keys, profiles.tagsOf(userId), 2).filter { it.score > 4 }
    val questions = run.chosenQuestions?.mapNotNull(ProbeQuestions::get)
      ?.filter { q -> q.covers.none { it in run.evidence } }?.take(3)
      ?.takeIf { it.isNotEmpty() } ?: ProbeQuestions.pick(run.evidence.keys)
    return Investigation(
      run.evidence.values.toList(), run.ruleEvidence, chosen.take(3), questions, run.summary, run.transcript,
      run.links.values.toList(), run.reportHits, "ai", run.rejected, run.steps,
    )
  }

  private fun handle(userId: UUID, run: Run, name: String, args: Map<String, Any?>, emit: (AgentStep) -> Unit): String = when (name) {
    "ghi_noi_dung_anh" -> {
      run.transcript = (args["noi_dung"] as? String).orEmpty().take(6000)
      emit(AgentStep(name, "Đã đọc chữ trong ảnh"))
      "Đã lưu nội dung ảnh (${run.transcript!!.length} ký tự)."
    }
    "quet_dau_hieu" -> {
      emit(AgentStep(name, "Đang quét dấu hiệu"))
      run.ruleEvidence = RuleDetector.scan(run.fullText)
      if (run.ruleEvidence.isEmpty()) {
        "Bộ dò theo luật không thấy dấu hiệu nào."
      } else {
        Json.write(run.ruleEvidence.map { mapOf("ma" to it.code, "ten" to Signals.get(it.code)?.name, "trich" to it.quote, "ghi_chu" to it.note) })
      }
    }
    "tim_the_chieu_tro" -> {
      val q = (args["truy_van"] as? String).orEmpty()
      emit(AgentStep(name, "Đang so với các chiêu đã biết", q))
      val found = retriever.search("$q ${run.fullText.take(800)}", run.evidence.keys + run.ruleEvidence.map { it.code }, profiles.tagsOf(userId), 3)
      found.forEach { run.cards[it.card.id] = it }
      if (found.isEmpty()) {
        "Không có thẻ nào đủ giống."
      } else {
        val seen = caseStats.recentByCard()
        Json.write(found.map { r ->
          val c = r.card
          mapOf(
            // Kept short: this result is re-sent on every later turn of the loop, so each extra line costs tokens again.
            "id" to c.id, "ten" to c.title, "nhom" to c.group, "cac_buoc" to c.steps.take(3), "cau_noi" to c.phrases.take(3), "dau_hieu" to c.signals,
            "cach_kiem_chung" to c.verify.take(220), "diem" to "%.1f".format(r.score),
            // Community data (RAG over users' shared, anonymized cases): how many met it lately, and the latest case as data.
            "so_nguoi_gap_30_ngay" to (seen[c.id] ?: 0),
            "ca_thuc_te_gan_nhat" to caseStats.latestStory(c.id)?.let { Guard.defang(it).take(200) },
          )
        })
      }
    }
    "kiem_tra_link" -> {
      val url = (args["url"] as? String).orEmpty()
      emit(AgentStep(name, "Đang kiểm tra link", LinkChecker.check(url).host))
      val report = LinkChecker.check(url)
      run.links[report.host] = report
      val community = reports.lookup(report.host)
      if (community.reports > 0) addReportHit(run, community, url)
      Json.write(mapOf("ten_mien" to report.host, "dang_ngo" to report.suspicious, "ly_do" to report.reasons, "chinh_thuc_cua" to report.officialMatch, "bao_cao_cong_dong" to community.reports))
    }
    "kiem_tra_tai_khoan" -> {
      val v = (args["gia_tri"] as? String).orEmpty()
      emit(AgentStep(name, "Đang tra số trong báo cáo cộng đồng"))
      val hit = reports.lookup(v)
      if (hit.reports > 0) addReportHit(run, hit, v)
      Json.write(mapOf("loai" to hit.kind, "so_bao_cao" to hit.reports, "ghi_chu" to hit.note))
    }
    "xem_ho_so_nguoi_dung" -> {
      emit(AgentStep(name, "Đang xem hồ sơ của bạn"))
      "Hồ sơ: ${profiles.contextLine(userId) ?: "chưa có"}\nLần kiểm tra trước:\n${history.summary(userId)}"
    }
    "ghi_bang_chung" -> {
      val code = (args["ma_dau_hieu"] as? String).orEmpty().uppercase()
      val quote = (args["trich_dan"] as? String).orEmpty().trim()
      val signal = Signals.get(code)
      when {
        signal == null -> "Từ chối: mã dấu hiệu không có trong bảng."
        !QuoteVerifier.appearsIn(quote, run.fullText) -> {
          run.rejected++
          "Từ chối: câu trích không có nguyên văn trong tin nhắn. Hãy chép đúng chữ trong tin nhắn."
        }
        else -> {
          val source = if (QuoteVerifier.appearsIn(quote, run.input.text)) "message" else "image"
          run.evidence.putIfAbsent(code, Evidence(code, quote, source, args["ly_do"] as? String))
          emit(AgentStep(name, "Ghi bằng chứng: ${signal.name}", quote))
          "Đã ghi $code."
        }
      }
    }
    "khong_lien_quan" -> {
      val kind = (args["loai"] as? String)?.takeIf { it in app.dung30s.risk.OffTopicRules.KINDS } ?: "off_topic"
      val said = (args["tra_loi"] as? String)?.trim()?.take(240)?.takeIf { it.isNotEmpty() && !it.contains("an toàn", ignoreCase = true) }
      run.offTopic = app.dung30s.risk.OffTopic(kind, said ?: app.dung30s.risk.OffTopicRules.reply(kind))
      emit(AgentStep(name, "Không phải tin nhắn cần kiểm tra"))
      "Đã ghi nhận."
    }
    "ket_thuc_dieu_tra" -> {
      @Suppress("UNCHECKED_CAST")
      run.chosenCards = (args["the_giong_nhat"] as? List<String>).orEmpty().filter { it in run.cards }.take(3)
      @Suppress("UNCHECKED_CAST")
      run.chosenQuestions = (args["cau_hoi"] as? List<String>).orEmpty().take(3)
      run.summary = (args["tom_tat"] as? String).orEmpty()
      emit(AgentStep(name, "Chọn câu hỏi cần hỏi thêm"))
      "Đã kết thúc."
    }
    else -> "Không có công cụ $name."
  }

  /**
   * Every phone number, account and link in the message is looked up in the community reports by code, whatever the
   * model chose to check. Each lookup is kept, also "nobody reported it", so the verdict can say how many people
   * reported that number; a reported one is evidence R1.
   */
  private fun sweepReports(text: String, hits: MutableList<app.dung30s.knowledge.ReportLookup>, evidence: MutableMap<String, Evidence>) {
    for (f in ReportExtractor.extract(text)) {
      if (hits.any { it.kind == f.kind && reports.normalize(it.kind, it.value) == f.norm }) continue
      val hit = reports.lookup(f.value).copy(value = f.value.trim())
      hits += hit
      if (hit.reports > 0 && QuoteVerifier.appearsIn(f.value.trim(), text)) evidence.putIfAbsent("R1", Evidence("R1", f.value.trim(), "message", hit.note))
    }
  }

  private fun addReportHit(run: Run, hit: app.dung30s.knowledge.ReportLookup, raw: String) {
    run.reportHits += hit
    if (QuoteVerifier.appearsIn(raw, run.fullText)) run.evidence.putIfAbsent("R1", Evidence("R1", raw, "message", hit.note))
  }

  /** The same investigation without a model: rules, retrieval, link and report checks, default questions. */
  fun runRules(userId: UUID, input: CheckInput, onStep: (AgentStep) -> Unit): Investigation {
    val steps = mutableListOf<AgentStep>()
    val emit = { s: AgentStep -> steps += s; onStep(s) }
    val text = input.text
    emit(AgentStep("start", "Đang đọc tin nhắn"))
    emit(AgentStep("quet_dau_hieu", "Đang quét dấu hiệu"))
    val evidence = LinkedHashMap<String, Evidence>()
    RuleDetector.scan(text).forEach { evidence[it.code] = it.copy(source = "message") }
    val links = LinkChecker.extractUrls(text).map(LinkChecker::check)
    val hits = mutableListOf<app.dung30s.knowledge.ReportLookup>()
    if (links.isNotEmpty()) emit(AgentStep("kiem_tra_link", "Đang kiểm tra link", links.first().host))
    if (ReportExtractor.extract(text).any { it.kind != "LINK" }) emit(AgentStep("kiem_tra_tai_khoan", "Đang tra số trong báo cáo cộng đồng"))
    sweepReports(text, hits, evidence)
    emit(AgentStep("tim_the_chieu_tro", "Đang so với các chiêu đã biết"))
    val cards = retriever.search(text, evidence.keys, profiles.tagsOf(userId), 3)
    evidence.values.filter { it.code != "R1" }.forEach { emit(AgentStep("ghi_bang_chung", "Ghi bằng chứng: ${Signals.get(it.code)?.name}", it.quote)) }
    emit(AgentStep("ket_thuc_dieu_tra", "Chọn câu hỏi cần hỏi thêm"))
    val best = cards.filter { it.score > 4 }.take(1)
    // A reminder or a notice that asks for nothing needs no probe questions.
    val questions = if (evidence.isEmpty() && !RuleDetector.asksSomething(text)) emptyList() else ProbeQuestions.pick(evidence.keys)
    return Investigation(
      evidence.values.toList(), evidence.values.filter { it.code != "R1" }, best, questions,
      best.firstOrNull()?.card?.summary.orEmpty(), null, links, hits, "rules", 0, steps,
    )
  }
}
