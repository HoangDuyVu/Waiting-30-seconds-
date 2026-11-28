package app.dung30s.ai

import app.dung30s.security.Guard
import app.dung30s.common.Json
import app.dung30s.knowledge.ScamCard
import app.dung30s.learn.QuizQuestion
import app.dung30s.learn.Quizzes
import app.dung30s.risk.Group
import app.dung30s.risk.QuoteVerifier
import app.dung30s.risk.Signals
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Writes the 5-question quiz shown after a user finishes reading a scam card.
 *
 * Claude writes the questions from the card text only (one structured-output call). Code then checks every
 * question: 4 distinct options, a valid answer index, and an evidence quote that really appears in the card.
 * Questions that fail are dropped and the gap is filled from [RuleQuiz], which builds questions straight
 * from the card's fields. Options are shuffled by code, so the right answer is not always in the same place.
 */
@Component
class QuizAgent(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val questionSchema: Map<String, Any> = mapOf(
    "type" to "object",
    "properties" to mapOf(
      "cau_hoi" to Tools.str("Tối đa 22 chữ"),
      "lua_chon" to mapOf("type" to "array", "items" to mapOf("type" to "string"), "description" to "Đúng 4 lựa chọn, mỗi lựa chọn tối đa 14 chữ"),
      "dap_an" to mapOf("type" to "integer", "description" to "Vị trí lựa chọn đúng, từ 0 đến 3"),
      "giai_thich" to Tools.str("Một câu ngắn"),
      "dan_chung" to Tools.str("Đoạn chép nguyên văn trong bài làm căn cứ cho đáp án đúng"),
    ),
    "required" to listOf("cau_hoi", "lua_chon", "dap_an", "giai_thich", "dan_chung"),
    "additionalProperties" to false,
  )
  private val schema = Tools.objectSchema(mapOf("cau_hoi" to mapOf("type" to "array", "items" to questionSchema)))

  /** Returns the questions (options already shuffled) and who made them: "ai" or "rules". */
  fun make(card: ScamCard, others: List<ScamCard>, meter: UsageMeter): Pair<List<QuizQuestion>, String> {
    val rules = RuleQuiz.forCard(card, others)
    if (claude.enabled) {
      try {
        val ai = ask(card, meter)
        if (ai.size >= 3) {
          val filled = (ai + rules.filter { r -> ai.none { it.q.equals(r.q, ignoreCase = true) } }).take(Quizzes.SIZE)
          return Quizzes.shuffle(card.id, filled) to "ai"
        }
        log.info("Quiz for {}: only {} AI questions passed the checks, using rules", card.id, ai.size)
      } catch (e: AiUnavailable) {
        log.info("Quiz fell back to rules: {}", e.message)
      } catch (e: Exception) {
        log.warn("Quiz output unreadable: {}", e.toString())
      }
    }
    return Quizzes.shuffle(card.id, rules) to "rules"
  }

  private fun ask(card: ScamCard, meter: UsageMeter): List<QuizQuestion> {
    val lesson = lessonText(card)
    val params = claude.base(Prompts.quizWriter, 4000, claude.effort("low"), schema, ClaudeGateway.Tier.FAST)
      .addUserMessage(Guard.wrap("bai", lesson))
      .build()
    val out = Json.read<Map<String, List<Map<String, Any?>>>>(claude.text(claude.create(params, meter)))
    return out["cau_hoi"].orEmpty().mapNotNull { check(it, lesson) }.distinctBy { it.q.lowercase() }.take(Quizzes.SIZE)
  }

  /** Keeps a model-written question only if it is well-formed and its evidence is really in the lesson. */
  private fun check(raw: Map<String, Any?>, lesson: String): QuizQuestion? {
    val q = (raw["cau_hoi"] as? String)?.trim().orEmpty()
    val options = (raw["lua_chon"] as? List<*>)?.map { it.toString().trim() }.orEmpty()
    val answer = (raw["dap_an"] as? Number)?.toInt() ?: return null
    val why = (raw["giai_thich"] as? String)?.trim().orEmpty()
    val evidence = (raw["dan_chung"] as? String)?.trim().orEmpty()
    val ok = q.isNotBlank() && q.length <= 200 &&
      options.size == 4 && options.all { it.isNotBlank() && it.length <= 120 } && options.map { it.lowercase() }.toSet().size == 4 &&
      answer in 0..3 && why.isNotBlank() &&
      QuoteVerifier.appearsIn(evidence, lesson)
    return if (ok) QuizQuestion(q, options, answer, why, evidence) else null
  }

  companion object {
    /** The card as the model reads it; the evidence check runs against this same text. */
    fun lessonText(card: ScamCard): String = buildString {
      appendLine("Tên chiêu: ${card.title}")
      appendLine("Tóm tắt: ${card.summary}")
      if (card.steps.isNotEmpty()) appendLine("Kịch bản:\n" + card.steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))
      if (card.phrases.isNotEmpty()) appendLine("Câu kẻ lừa hay nói:\n" + card.phrases.joinToString("\n") { "- $it" })
      val signs = card.signals.mapNotNull { Signals.get(it)?.name }
      if (signs.isNotEmpty()) appendLine("Dấu hiệu: " + signs.joinToString("; "))
      append("Cách kiểm chứng: ${card.verify}")
    }
  }
}

/**
 * Builds a quiz from a card's own fields when Claude is not available. Every right answer is copied from the card;
 * wrong answers come from fixed lists of harmless lines and unsafe actions, or from other cards' scripts.
 * Options are returned unshuffled (right answer first); the caller shuffles.
 */
object RuleQuiz {
  private val harmlessLines = listOf(
    "Mai 8 giờ họp lớp ở phòng B2 nhé",
    "Đơn hàng của bạn đang được giao",
    "Nhớ mang thẻ sinh viên khi đi thi",
    "Tối nay cả nhà ăn cơm lúc 7 giờ",
    "Thư viện mở cửa đến 9 giờ tối",
  )
  private val unsafeActions = listOf(
    "Chuyển trước một khoản nhỏ để thử",
    "Làm theo ngay cho kịp hạn họ đưa ra",
    "Gọi lại số ghi trong tin nhắn để hỏi",
    "Giữ bí mật, không kể với ai",
    "Gửi ảnh căn cước để họ xác minh",
  )
  /** Things an honest person does; never what a scammer in our cards does. */
  private val honestMoves = listOf(
    "Khuyên bạn hỏi ý kiến người thân trước",
    "Cho bạn vài ngày để suy nghĩ",
    "Đề nghị gặp trực tiếp ở nơi công cộng",
    "Bảo bạn tự gọi tổng đài chính thức",
  )
  private val notSigns = listOf(
    "Tin nhắn gửi vào buổi sáng",
    "Người gửi dùng ảnh đại diện có hoa",
    "Tin nhắn có biểu tượng cảm xúc",
    "Tin nhắn dài hơn ba dòng",
  )

  fun forCard(card: ScamCard, others: List<ScamCard>): List<QuizQuestion> {
    val seed = card.id.hashCode().let { if (it < 0) -it else it }
    fun <T> pick(list: List<T>, n: Int, offset: Int = 0): List<T> = List(minOf(n, list.size)) { list[(seed + offset + it) % list.size] }
    val rivals = others.filter { it.id != card.id && it.group != card.group }.sortedBy { it.id }

    val out = mutableListOf<QuizQuestion>()
    card.phrases.firstOrNull()?.let { phrase ->
      out += QuizQuestion("Câu nào kẻ lừa hay nói trong chiêu này?", listOf(phrase.trimEnd('.')) + pick(harmlessLines, 3), 0, "Đây là câu hay gặp được ghi trong bài.", phrase)
    }
    shortVerify(card.verify).let { v ->
      out += QuizQuestion("Gặp tình huống như bài, bạn nên làm gì?", listOf(v) + pick(unsafeActions, 3, 1), 0, card.verify, v)
    }
    card.steps.getOrNull(1)?.let { step ->
      out += QuizQuestion("Kẻ lừa trong chiêu này thường làm gì?", listOf(step.trimEnd('.')) + pick(honestMoves, 3, 2), 0, "Đây là một bước trong kịch bản của chiêu này.", step)
    }
    val sign = card.signals.mapNotNull { Signals.get(it) }.sortedBy { if (it.group == Group.A) 0 else 1 }.firstOrNull()
    sign?.let { s ->
      out += QuizQuestion("Đâu là dấu hiệu lừa đảo của chiêu này?", listOf(s.name) + pick(notSigns, 3, 3), 0, s.description, s.name)
    }
    val line = card.phrases.getOrNull(1) ?: card.phrases.firstOrNull()
    val wrongTitles = rivals.map { it.title }.distinct().let { pick(it, 3, 4) }
    if (line != null && wrongTitles.size == 3) {
      out += QuizQuestion("Tin nhắn \"${line.trimEnd('.')}\" thuộc chiêu nào?", listOf(card.title) + wrongTitles, 0, "Câu này nằm trong bài \"${card.title}\".", line)
    }
    out += general
    return out.take(Quizzes.SIZE)
  }

  /** Questions that fit every card; used to make up five. */
  private val general = listOf(
    QuizQuestion(
      "Nếu lỡ chuyển tiền rồi, việc đầu tiên nên làm là gì?",
      listOf("Gọi ngay tổng đài ngân hàng hoặc ví", "Chuyển thêm để lấy lại khoản đã mất", "Trả phí cho dịch vụ lấy lại tiền", "Xóa hết tin nhắn với kẻ lừa"),
      0, "Gọi sớm để ngân hàng tạm khóa và tra soát. Xem thêm mục Lỡ bị lừa.",
    ),
    QuizQuestion(
      "Ai được biết mã OTP của bạn?",
      listOf("Chỉ mình bạn", "Nhân viên ngân hàng gọi đến", "Công an đang điều tra", "Người thân nhắn hỏi gấp"),
      0, "Ngân hàng, công an không bao giờ hỏi mã OTP.",
    ),
    QuizQuestion(
      "Người quen nhắn mượn tiền gấp. Kiểm chứng thế nào?",
      listOf("Gọi lại số bạn đã lưu từ trước", "Hỏi lại trong cùng cuộc chat", "Chuyển trước rồi hỏi sau", "Xem ảnh đại diện có đúng không"),
      0, "Tài khoản chat có thể đã bị chiếm; gọi số đã lưu mới chắc.",
    ),
  )

  /** One or two sentences of the verify text, short enough for an answer button. */
  private fun shortVerify(verify: String): String {
    val sentences = verify.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotBlank() }
    var out = ""
    for (s in sentences) {
      val next = if (out.isEmpty()) s else "$out $s"
      if (out.isNotEmpty() && next.length > 110) break
      out = next
      if (out.length >= 40) break
    }
    return out.trimEnd('.')
  }
}
