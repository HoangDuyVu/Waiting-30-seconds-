package app.dung30s.ai

import app.dung30s.config.AppProperties
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.AuditService
import app.dung30s.security.Capability
import app.dung30s.usage.UsageMeter
import com.anthropic.models.messages.MessageParam
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.WebSearchTool20260209
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Entity
@Table(name = "research_runs")
class ResearchRun(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "started_at") val startedAt: Instant = Instant.now(),
  @Column(name = "finished_at") var finishedAt: Instant? = null,
  @Column(name = "trigger_by") val triggerBy: String,
  var found: Int = 0,
  var drafted: Int = 0,
  var status: String = "RUNNING",
  var note: String? = null,
)

interface ResearchRunRepository : JpaRepository<ResearchRun, UUID> {
  fun findTop10ByOrderByStartedAtDesc(): List<ResearchRun>
  fun countByStartedAtAfter(after: Instant): Long
}

/**
 * The daily research agent: Claude searches the web (only on the fixed list of official and press sites) for new scam
 * warnings, skips tricks already in the knowledge base, and hands each new article to the curator, which writes a
 * DRAFT card. Nothing is published without a person. Caps: searches per run, drafts per run, runs per day.
 * Everything it picks (articles, and videos or reels from the video hosts) also goes to "Lướt tin": articles from the
 * allow-listed sites show at once, videos wait for a team member to approve them.
 */
@Component
class ResearchAgent(
  private val claude: ClaudeGateway,
  private val curator: CardCuratorAgent,
  private val cards: ScamCardRepository,
  private val runs: ResearchRunRepository,
  private val policy: AgentPolicy,
  private val audit: AuditService,
  private val props: AppProperties,
  private val feed: app.dung30s.knowledge.FeedService,
) {
  private val log = LoggerFactory.getLogger(javaClass)
  private val vn = ZoneId.of("Asia/Ho_Chi_Minh")

  private val saveTool = Tools.tool(
    "luu_ket_qua",
    "Lưu danh sách bài báo và video cảnh báo thủ đoạn mới đã chọn. Gọi một lần ở cuối.",
    mapOf(
      "bai" to mapOf(
        "type" to "array",
        "description" to "Tối đa 8 mục",
        "items" to mapOf(
          "type" to "object",
          "properties" to mapOf(
            "url" to Tools.str("Đường link bài, chép đúng từ kết quả tìm kiếm"),
            "tieu_de" to Tools.str("Tiêu đề bài"),
            "thu_doan" to Tools.str("Một câu mô tả thủ đoạn"),
            "loai" to Tools.str("bai_bao hoặc video", listOf("bai_bao", "video")),
            "ngay" to Tools.str("Ngày đăng yyyy-mm-dd nếu thấy trong kết quả, không thì để trống"),
          ),
          "required" to listOf("url", "tieu_de", "thu_doan", "loai", "ngay"),
          "additionalProperties" to false,
        ),
      ),
    ),
  )

  @Scheduled(cron = "\${app.research.cron:0 0 6 * * *}", zone = "Asia/Ho_Chi_Minh")
  fun daily() {
    if (props.research.enabled && claude.enabled) run("schedule")
  }

  /** Starts a run in the background and returns it right away (status RUNNING). */
  fun start(trigger: String): ResearchRun {
    val today = LocalDate.now(vn).atStartOfDay(vn).toInstant()
    if (runs.countByStartedAtAfter(today) >= props.research.maxRunsPerDay) {
      return runs.save(ResearchRun(triggerBy = trigger, status = "SKIPPED", note = "Đã chạy đủ ${props.research.maxRunsPerDay} lần hôm nay", finishedAt = Instant.now()))
    }
    if (!claude.enabled) {
      return runs.save(ResearchRun(triggerBy = trigger, status = "SKIPPED", note = "Cần bật AI (Claude) để tìm kiếm web", finishedAt = Instant.now()))
    }
    val row = runs.save(ResearchRun(triggerBy = trigger))
    Thread.ofVirtual().start { work(row) }
    return row
  }

  fun run(trigger: String): ResearchRun = start(trigger)

  fun recent(): List<ResearchRun> = runs.findTop10ByOrderByStartedAtDesc()

  private fun work(row: ResearchRun) {
    val meter = UsageMeter()
    try {
      policy.require(AgentId.RESEARCHER, Capability.WEB_SEARCH_ALLOWLIST, null)
      val picked = search(meter)
      row.found = picked.size
      val draftedFrom = mutableMapOf<String, String>()
      val known = cards.findAll().mapNotNull { it.sourceUrl?.lowercase()?.trimEnd('/') }.toSet()
      val hosts = props.curator.allowedHosts.map { it.lowercase() }
      val fresh = picked.filter { p ->
        val url = p["url"].orEmpty()
        val host = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
        host != null && hosts.any { host == it || host.endsWith(".$it") } && url.lowercase().trimEnd('/') !in known
      }.take(props.research.maxDrafts)
      val notes = mutableListOf<String>()
      for (p in fresh) {
        try {
          val r = curator.draft(null, p["url"], meter, AgentId.RESEARCHER)
          row.drafted++
          draftedFrom[p["url"].orEmpty()] = r.card.id
          notes += "Nháp: ${r.card.title}" + if (r.possibleDuplicates.isNotEmpty()) " (có thể trùng ${r.possibleDuplicates.joinToString()})" else ""
        } catch (e: Exception) {
          notes += "Bỏ qua ${p["url"]}: ${e.message?.take(80)}"
        }
      }
      // "Lướt tin": keep every pick (new links only), linked to the card drafted from it when there is one.
      val added = picked.mapNotNull { p ->
        runCatching {
          feed.add(
            app.dung30s.knowledge.FeedCandidate(
              url = p["url"].orEmpty(), title = p["tieu_de"].orEmpty(), hook = p["thu_doan"],
              publishedOn = p["ngay"]?.let { d -> runCatching { LocalDate.parse(d.trim()) }.getOrNull() },
              cardId = draftedFrom[p["url"].orEmpty()],
            ),
            "research",
          )
        }.getOrNull()
      }
      val waiting = added.count { it.status == "PENDING" }
      notes += "Lướt tin: thêm ${added.size} mục" + if (waiting > 0) " ($waiting video chờ duyệt)" else ""
      row.status = "DONE"
      row.note = (listOf("Tìm thấy ${picked.size} mục, ${fresh.size} bài mới cho thẻ.") + notes + "Token: vào ${meter.inputTokens.get()}, ra ${meter.outputTokens.get()}").joinToString("\n").take(2000)
      audit.record(null, AgentId.RESEARCHER.name, "research-run", true, "found=${picked.size} drafted=${row.drafted}")
    } catch (e: Exception) {
      log.warn("Research run failed: {}", e.toString())
      row.status = "FAILED"
      row.note = (e.message ?: e.toString()).take(500)
    } finally {
      row.finishedAt = Instant.now()
      runs.save(row)
    }
  }

  /** The search loop: web_search runs on Anthropic's side; the model ends by calling luu_ket_qua. */
  private fun search(meter: UsageMeter): List<Map<String, String>> {
    val known = cards.findByStatus("PUBLISHED").joinToString("\n") { "- ${it.title}" }
    val drafts = cards.findByStatus("DRAFT").joinToString("\n") { "- ${it.title}" }
    val shown = feed.recentTitles(30).joinToString("\n") { "- $it" }
    val domains = props.curator.allowedHosts + props.research.videoHosts
    // The newer web search (dynamic filtering) exists on Opus/Sonnet 5.x; Haiku 5.5 gets the basic version.
    val basicSearch = claude.researchModel.contains("haiku")
    val history = mutableListOf(
      MessageParam.ofUserOfContentBlockParams(
        listOf(
          com.anthropic.models.messages.ContentBlockParam.ofText(
            "Hôm nay là ${LocalDate.now(vn)}. Tìm các bài báo và video cảnh báo thủ đoạn lừa đảo mới trong khoảng 14 ngày gần đây.\n" +
              "<kho_hien_co>\n$known\n$drafts\n</kho_hien_co>\n<da_dang_luot_tin>\n$shown\n</da_dang_luot_tin>",
          ),
        ),
      ),
    )
    var turns = 0
    while (turns++ < 6) {
      val b = claude.base(Prompts.researcher, 6000, claude.effort("low"), tier = ClaudeGateway.Tier.RESEARCH).messages(history)
      if (basicSearch) {
        b.addTool(com.anthropic.models.messages.WebSearchTool20250305.builder().maxUses(props.research.maxSearches).allowedDomains(domains).build())
      } else {
        b.addTool(WebSearchTool20260209.builder().maxUses(props.research.maxSearches).allowedDomains(domains).build())
      }
      val params = b.addTool(saveTool).build()
      val msg = claude.create(params, meter)
      history += msg.toParam()
      val uses = msg.content().mapNotNull { it.toolUse().orElse(null) }
      val save = uses.firstOrNull { it.name() == "luu_ket_qua" }
      if (save != null) {
        if (!policy.checkTool(AgentId.RESEARCHER, save.name(), null)) return emptyList()
        @Suppress("UNCHECKED_CAST")
        val items = (Tools.input(save._input())["bai"] as? List<Map<String, Any?>>).orEmpty()
        return items.map { m -> m.mapValues { it.value?.toString().orEmpty() } }.filter { it["url"].orEmpty().startsWith("http") }.take(props.research.maxFeedItems)
      }
      when (msg.stopReason().orElse(null)) {
        StopReason.PAUSE_TURN -> continue // a long server-side search paused; send the turn back to let it finish
        StopReason.TOOL_USE -> {
          // Any other client tool name is not on this agent's list: refuse it and let the model carry on.
          val results = uses.map { u ->
            policy.checkTool(AgentId.RESEARCHER, u.name(), null)
            com.anthropic.models.messages.ContentBlockParam.ofToolResult(
              com.anthropic.models.messages.ToolResultBlockParam.builder().toolUseId(u.id()).content("Công cụ không được phép.").isError(true).build(),
            )
          }
          history += MessageParam.ofUserOfContentBlockParams(results)
        }
        else -> return emptyList()
      }
    }
    return emptyList()
  }
}
