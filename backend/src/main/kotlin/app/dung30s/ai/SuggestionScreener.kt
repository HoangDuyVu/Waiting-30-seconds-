package app.dung30s.ai

import app.dung30s.common.Json
import app.dung30s.knowledge.CardMatch
import app.dung30s.knowledge.CardRetriever
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.risk.LinkChecker
import app.dung30s.risk.TextFold
import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.Capability
import app.dung30s.security.Guard
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

/** What a user suggested, with what we could learn about it without opening the page. */
data class Suggestion(
  val url: String,
  val host: String,
  /** ARTICLE, VIDEO or REEL. */
  val kind: String,
  /** The page's or video's own title, when the platform or an allow-listed site gave one. */
  val title: String?,
  /** The video's channel. */
  val author: String?,
  val note: String?,
)

/**
 * The screening result. `verdict`: OK (looks right), UNSURE (a person should look closely) or REJECT (filtered out).
 * `reason` is written so both the suggester and the team can read it.
 */
data class Screening(
  val verdict: String,
  val reason: String,
  val by: String,
  val title: String? = null,
  val hook: String? = null,
  val cardId: String? = null,
)

/** The code-side checks: they run before any model and are the only ones when AI is off. */
object SuggestRules {
  /**
   * A link that hides where it goes, or imitates a brand, is not a warning anyone should open from our feed: it is
   * more likely the scam itself. Returns the reason, or null when the link is fine.
   */
  fun linkProblem(url: String): String? {
    if (!url.startsWith("https://")) return "Chỉ nhận link https, link http dễ bị giả mạo."
    val r = LinkChecker.check(url)
    return when {
      r.reasons.any { it.startsWith("Link rút gọn") } -> "Link rút gọn che mất trang đích. Bạn gửi link gốc của bài hoặc video nhé."
      r.reasons.any { it.contains("địa chỉ IP") || it.contains("punycode") } -> "Link có dấu hiệu của trang giả mạo, không phải bài cảnh báo. Nếu gặp link này, bạn báo cho Tofu trong mục Kiểm tra nhé."
      r.reasons.any { it.startsWith("Có chữ") } -> "Tên miền mượn tên một thương hiệu nhưng không phải trang chính thức. Có thể đây chính là trang lừa đảo: bạn báo cho Tofu trong mục Kiểm tra nhé."
      else -> null
    }
  }

  private val onTopic = Regex("""\b(lua dao|bi lua|lua tien|canh bao|thu doan|chieu (lua|tro|moi)|gia danh|mao danh|scam|chiem doat|danh cap|otp|deepfake|chiem tai khoan|hack|nan nhan|tan cong mang|an ninh mang|phong tranh|tinh tao)\b""")
  private val promo = Regex("""\b(kiem tien|thu nhap (cao|thu dong|khung)|hoa hong|dang ky ngay|khoa hoc|ma giam gia|tuyen ctv|tuyen cong tac vien|inbox|lien he ngay|lai suat|dau tu sinh loi|giam gia|flash sale)\b""")

  fun isOnTopic(text: String) = onTopic.containsMatchIn(TextFold.fold(text))

  /**
   * Rules alone: never filters a link out on topic (a person decides), only marks what looks off-topic or like an ad.
   * Only the link's own title can make it OK: the suggester's note is their claim, so on its own it gives UNSURE.
   */
  fun screen(s: Suggestion): Screening {
    val own = listOfNotNull(s.title, s.author).joinToString(" \n ")
    val all = listOfNotNull(own, s.note).joinToString(" \n ")
    return when {
      promo.containsMatchIn(TextFold.fold(all)) && !isOnTopic(own) ->
        Screening("UNSURE", "Tiêu đề hoặc lời nhắn giống quảng cáo, kiếm tiền; cần người xem kỹ.", "rules", s.title)
      s.title.isNullOrBlank() ->
        Screening("UNSURE", "Không đọc được tiêu đề của link; cần người mở xem.", "rules")
      isOnTopic(own) -> Screening("OK", "Tiêu đề nói về lừa đảo hoặc cảnh báo.", "rules", s.title)
      s.note != null && isOnTopic(s.note) ->
        Screening("UNSURE", "Lời nhắn nói về lừa đảo nhưng tiêu đề thì không; cần người xem kỹ.", "rules", s.title)
      else -> Screening("UNSURE", "Tiêu đề chưa thấy nhắc tới lừa đảo; cần người xem kỹ.", "rules", s.title)
    }
  }
}

/**
 * The screening agent for user suggestions in "Lướt tin" (a first check, not the decision). Code first rejects links
 * that hide their target or imitate a brand; then Claude reads the link's metadata and the user's note and says
 * OK, UNSURE or REJECT, writes a short title and hook, and may link a published card (checked against the store).
 * Without AI, rules mark each suggestion OK or UNSURE. Every suggestion it keeps still waits for a team member.
 */
@Component
class SuggestionScreener(
  private val claude: ClaudeGateway,
  private val retriever: CardRetriever,
  private val cards: ScamCardRepository,
  private val policy: AgentPolicy,
) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val schema = Tools.objectSchema(
    mapOf(
      "lien_quan" to mapOf("type" to "boolean", "description" to "Có phải cảnh báo, tin hoặc hướng dẫn phòng tránh lừa đảo"),
      "an_toan" to mapOf("type" to "boolean", "description" to "Không quảng cáo, không hướng dẫn lừa, không nội dung xấu"),
      "danh_gia" to Tools.str("Kết luận", listOf("OK", "UNSURE", "REJECT")),
      "ly_do" to Tools.str("Một câu ngắn giải thích kết luận"),
      "tieu_de" to Tools.str("Tiêu đề ngắn cho Lướt tin, tối đa 90 ký tự"),
      "thu_doan" to Tools.str("Một câu mô tả thủ đoạn, rỗng nếu không rõ"),
      "the" to Tools.str("Mã thẻ chiêu trò khớp nhất, rỗng nếu không có"),
    ),
  )

  fun screen(userId: UUID, s: Suggestion, meter: UsageMeter): Screening {
    policy.require(AgentId.SCREENER, Capability.READ_KNOWLEDGE, userId)
    SuggestRules.linkProblem(s.url)?.let { return Screening("REJECT", it, "rules") }
    val rules = SuggestRules.screen(s)
    val ai = if (claude.enabled) ask(s, meter) else null
    val result = ai ?: rules
    // A card link: the model's pick if it names a published card, else a clear match from the retriever.
    val cardId = result.cardId?.takeIf { id -> cards.findById(id).map { it.status == "PUBLISHED" }.orElse(false) }
      ?: CardMatch.clear(retriever.search(listOfNotNull(result.title ?: s.title, result.hook, s.note).joinToString(" "), limit = 2))?.card?.id
    return result.copy(cardId = cardId)
  }

  private fun ask(s: Suggestion, meter: UsageMeter): Screening? {
    val known = cards.findByStatus("PUBLISHED").joinToString("\n") { "${it.id}: ${it.title}" }
    val data = buildString {
      appendLine("link: ${s.url}")
      appendLine("trang: ${s.host}")
      appendLine("loai: ${s.kind}")
      appendLine("tieu_de_goc: ${s.title ?: "(không lấy được)"}")
      if (s.author != null) appendLine("kenh_dang: ${s.author}")
    }
    val note = s.note.orEmpty()
    return try {
      val params = claude.base(Prompts.suggestionScreener, 800, claude.effort("low"), schema, ClaudeGateway.Tier.FAST)
        .addUserMessage(
          "<the_chieu_tro>\n$known\n</the_chieu_tro>\n" + Guard.wrap("de_xuat", data) + "\n" + Guard.wrap("loi_nhan", note) +
            Guard.injectionNote(Guard.inspect(note + "\n" + (s.title ?: ""))),
        )
        .build()
      val out = Json.read<Map<String, Any?>>(claude.text(claude.create(params, meter)))
      val related = out["lien_quan"] != false
      val safe = out["an_toan"] != false
      val said = (out["danh_gia"] as? String)?.uppercase()?.takeIf { it in setOf("OK", "UNSURE", "REJECT") } ?: "UNSURE"
      // Both flags must hold for OK; either one false means the model judged it off-topic or unsafe.
      val verdict = when {
        !related || !safe -> "REJECT"
        said == "REJECT" -> "UNSURE" // flags say fine but the verdict says no: let a person decide
        else -> said
      }
      val reason = (out["ly_do"] as? String)?.trim()?.take(300).orEmpty().ifBlank {
        if (verdict == "REJECT") "Có vẻ không phải tin cảnh báo lừa đảo." else "Cần người duyệt xem kỹ."
      }
      Screening(
        verdict, reason, "ai",
        title = (out["tieu_de"] as? String)?.trim()?.take(120)?.ifBlank { null },
        hook = (out["thu_doan"] as? String)?.trim()?.take(300)?.ifBlank { null },
        cardId = (out["the"] as? String)?.trim()?.ifBlank { null },
      )
    } catch (e: AiUnavailable) {
      log.info("Suggestion screening fell back to rules: {}", e.message)
      null
    } catch (e: Exception) {
      log.warn("Suggestion screening output unreadable: {}", e.toString())
      null
    }
  }
}
