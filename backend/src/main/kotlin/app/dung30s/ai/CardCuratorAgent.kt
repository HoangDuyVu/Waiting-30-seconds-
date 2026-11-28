package app.dung30s.ai

import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.Capability
import app.dung30s.security.Guard
import app.dung30s.common.BadInput
import app.dung30s.common.Json
import app.dung30s.config.AppProperties
import app.dung30s.knowledge.CardRetriever
import app.dung30s.knowledge.CardSeed
import app.dung30s.knowledge.ScamCard
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.knowledge.toEntity
import app.dung30s.risk.RuleDetector
import app.dung30s.risk.Signals
import app.dung30s.risk.TextFold
import app.dung30s.usage.UsageMeter
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Cập nhật chiêu trò (plan 6A, agent 2): turns a warning article into a DRAFT card.
 * It only reads pages on a fixed allow-list of official and press sites, flags likely duplicates,
 * and never publishes: a team member approves each card before it reaches the feed or the RAG index.
 */
@Component
class CardCuratorAgent(
  private val claude: ClaudeGateway,
  private val repo: ScamCardRepository,
  private val retriever: CardRetriever,
  private val props: AppProperties,
  private val policy: AgentPolicy,
) {
  private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build()

  private val groups = listOf("Giả danh cơ quan", "Việc làm", "Đầu tư", "Vay tiền", "Mua bán", "Tình cảm", "Chiếm tài khoản", "Giả người quen")
  private val targets = listOf("Học sinh", "Sinh viên", "Đi làm", "Tự kinh doanh", "Nghỉ hưu", "Zalo", "Messenger", "Telegram", "TikTok", "SMS", "Việc làm thêm", "Vay tiền", "Đầu tư", "Mua bán online", "Hẹn hò")

  private val schema = Tools.objectSchema(
    mapOf(
      "ten" to Tools.str("Tên chiêu, tối đa 12 chữ"),
      "nhom" to Tools.str("Nhóm", groups),
      "tom_tat" to Tools.str("1-2 câu"),
      "doi_tuong" to Tools.strArray("Đối tượng hay bị nhắm", targets),
      "cac_buoc" to Tools.strArray("Các bước kịch bản"),
      "cau_noi" to Tools.strArray("Câu kẻ lừa hay nói"),
      "dau_hieu" to Tools.strArray("Mã dấu hiệu", Signals.all.map { it.code }),
      "cach_kiem_chung" to Tools.str("Một cách kiểm chứng cụ thể"),
    ),
  )

  data class DraftResult(val card: app.dung30s.knowledge.CardView, val possibleDuplicates: List<String>, val mode: String)

  fun draft(text: String?, url: String?, meter: UsageMeter, agent: AgentId = AgentId.CURATOR): DraftResult {
    policy.require(agent, Capability.WRITE_DRAFT_CARD, null)
    if (!url.isNullOrBlank()) policy.require(agent, Capability.WEB_FETCH_ALLOWLIST, null)
    val source = when {
      !url.isNullOrBlank() -> fetch(url)
      !text.isNullOrBlank() -> text
      else -> throw BadInput("Cần nội dung hoặc đường link")
    }.take(12000)
    var mode = "rules"
    val seed: CardSeed = if (claude.enabled) {
      try {
        val params = claude.base(Prompts.curator, 3000, claude.effort("low"), schema, ClaudeGateway.Tier.RESEARCH).addUserMessage(Guard.wrap("bai_viet", source) + Guard.injectionNote(Guard.inspect(source))).build()
        val o = Json.read<Map<String, Any?>>(claude.text(claude.create(params, meter)))
        mode = "ai"
        fromModel(o, url)
      } catch (e: AiUnavailable) {
        fromRules(source, url)
      }
    } else {
      fromRules(source, url)
    }
    val dupes = retriever.search("${seed.title} ${seed.summary}", seed.signals, limit = 3).filter { it.score > 6 }.map { it.card.title }
    val entity = seed.toEntity(status = "DRAFT", createdBy = if (mode == "ai") "agent" else "rules")
    repo.save(entity)
    return DraftResult(entity.view(), dupes, mode)
  }

  fun publish(id: String): ScamCard {
    val card = repo.findById(id).orElseThrow { BadInput("Không có thẻ $id") }
    card.status = "PUBLISHED"
    repo.save(card)
    retriever.rebuild()
    return card
  }

  fun drafts(): List<app.dung30s.knowledge.CardView> = repo.findByStatus("DRAFT").map { it.view() }

  private fun fetch(url: String): String {
    val uri = runCatching { URI(url) }.getOrNull() ?: throw BadInput("Link không hợp lệ")
    val host = uri.host?.lowercase() ?: throw BadInput("Link không hợp lệ")
    if (uri.scheme != "https" || props.curator.allowedHosts.none { host == it || host.endsWith(".$it") }) {
      throw BadInput("Chỉ đọc các trang trong danh sách nguồn chính thức: ${props.curator.allowedHosts.joinToString()}")
    }
    val res = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).header("User-Agent", "Dung30sCurator/0.1").GET().build(), HttpResponse.BodyHandlers.ofString())
    if (res.statusCode() !in 200..299) throw BadInput("Không đọc được trang (HTTP ${res.statusCode()})")
    return res.body().take(400_000)
      .replace(Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>"), " ")
      .replace(Regex("<[^>]+>"), " ")
      .replace(Regex("&nbsp;|&#160;"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  @Suppress("UNCHECKED_CAST")
  private fun fromModel(o: Map<String, Any?>, url: String?): CardSeed {
    val title = (o["ten"] as? String).orEmpty().ifBlank { "Chiêu mới chưa đặt tên" }
    return CardSeed(
      id = slug(title), title = title, group = (o["nhom"] as? String)?.takeIf { it in groups } ?: "Chiếm tài khoản",
      summary = (o["tom_tat"] as? String).orEmpty(),
      targets = (o["doi_tuong"] as? List<String>).orEmpty().filter { it in targets },
      steps = (o["cac_buoc"] as? List<String>).orEmpty(), phrases = (o["cau_noi"] as? List<String>).orEmpty(),
      signals = (o["dau_hieu"] as? List<String>).orEmpty().filter { Signals.get(it) != null },
      verify = (o["cach_kiem_chung"] as? String).orEmpty(),
      sourceName = url?.let { URI(it).host } ?: "Nội dung do người duyệt dán vào", sourceUrl = url, icon = "alert",
    )
  }

  private fun fromRules(source: String, url: String?): CardSeed {
    val title = source.lineSequence().map(String::trim).firstOrNull { it.length in 10..120 } ?: source.take(80)
    return CardSeed(
      id = slug(title), title = title, group = "Chiếm tài khoản", summary = source.take(300),
      targets = emptyList(), steps = emptyList(), phrases = emptyList(),
      signals = RuleDetector.scan(source).map { it.code }, verify = "Cần người duyệt bổ sung.",
      sourceName = url?.let { URI(it).host } ?: "Nội dung do người duyệt dán vào", sourceUrl = url, icon = "alert",
    )
  }

  private fun slug(title: String): String {
    val base = TextFold.loose(title).replace(' ', '-').take(60).trim('-').ifBlank { "the" }
    var id = base
    var n = 2
    while (repo.existsById(id)) id = "$base-${n++}"
    return id
  }
}
