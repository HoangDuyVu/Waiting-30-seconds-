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
import com.anthropic.models.messages.ThinkingConfigAdaptive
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
  /** JSON list of [TraceStep]: the agent's thinking and tool calls, then what code did with the result. */
  @Column(length = 200000) var trace: String? = null,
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
    // Every step is written to the row as it happens, so the admin tab can follow a run live.
    val trace = ResearchTrace { json -> row.trace = json; runCatching { runs.save(row) } }
    try {
      policy.require(AgentId.RESEARCHER, Capability.WEB_SEARCH_ALLOWLIST, null)
      val searchHosts = props.curator.allowedHosts + props.research.videoHosts
      trace.add(
        "guard", "Kiểm tra quyền của agent", "AgentPolicy",
        "Agent RESEARCHER chỉ có 4 quyền: đọc kho thẻ, tìm web và đọc trang trong danh sách cho phép, viết thẻ NHÁP. Không đăng được gì.",
        listOf(
          TraceItem("Tìm web: chỉ ${searchHosts.size} trang cho phép", note = searchHosts.joinToString(", "), ok = true),
          TraceItem("Tối đa ${props.research.maxSearches} lượt tìm, ${props.research.maxDrafts} thẻ nháp, ${props.research.maxRunsPerDay} lần chạy/ngày", ok = true),
          TraceItem("Đăng thẻ, đăng video", note = "cần người duyệt", ok = false),
        ),
      )
      val picked = search(meter, trace)
      row.found = picked.size

      // Code, not the model, decides what becomes a card: allowed host, not already in the store, within the cap.
      val known = cards.findAll().mapNotNull { it.sourceUrl?.lowercase()?.trimEnd('/') }.toSet()
      val hosts = props.curator.allowedHosts.map { it.lowercase() }
      val decisions = picked.map { p ->
        val url = p["url"].orEmpty()
        val host = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
        val reason = when {
          host == null -> "link hỏng"
          hosts.none { host == it || host.endsWith(".$it") } -> if (p["loai"] == "video") "video: chỉ vào Lướt tin" else "ngoài danh sách nguồn"
          url.lowercase().trimEnd('/') in known -> "đã có thẻ từ bài này"
          else -> null
        }
        p to reason
      }
      val fresh = decisions.filter { it.second == null }.map { it.first }.take(props.research.maxDrafts)
      if (picked.isNotEmpty()) {
        trace.add(
          "filter", "Lọc: ${fresh.size}/${picked.size} bài đi tiếp thành thẻ", "code",
          items = decisions.map { (p, reason) ->
            val over = reason == null && p !in fresh
            TraceItem(p["tieu_de"].orEmpty().ifBlank { p["url"].orEmpty() }, p["url"], reason ?: if (over) "quá giới hạn ${props.research.maxDrafts} thẻ/lượt" else "bài mới, nguồn chính thức", reason == null && !over)
          },
        )
      }

      val draftedFrom = mutableMapOf<String, String>()
      val notes = mutableListOf<String>()
      for (p in fresh) {
        val url = p["url"].orEmpty()
        val i = trace.add("draft", "Đọc bài và viết thẻ nháp", "CardCuratorAgent", items = listOf(TraceItem(p["tieu_de"].orEmpty(), url, "đang đọc trang…")), done = false)
        try {
          val r = curator.draft(null, url, meter, AgentId.RESEARCHER)
          row.drafted++
          draftedFrom[url] = r.card.id
          notes += "Nháp: ${r.card.title}" + if (r.possibleDuplicates.isNotEmpty()) " (có thể trùng ${r.possibleDuplicates.joinToString()})" else ""
          trace.finish(
            i, "Thẻ nháp: ${r.card.title}",
            items = listOfNotNull(
              TraceItem("Đọc trang ${runCatching { URI(url).host }.getOrNull().orEmpty()}", url, ok = true),
              TraceItem(if (r.mode == "ai") "Claude tách kịch bản, câu nói, dấu hiệu" else "Bộ luật tách nội dung (AI không chạy)", note = "${r.card.signals.size} dấu hiệu", ok = true),
              if (r.possibleDuplicates.isNotEmpty()) TraceItem("Có thể trùng: ${r.possibleDuplicates.joinToString()}", note = "tìm BM25 trong kho", ok = false) else TraceItem("Không trùng thẻ nào", note = "tìm BM25 trong kho", ok = true),
              TraceItem("Lưu trạng thái NHÁP", note = "chờ người duyệt", ok = null),
            ),
          )
        } catch (e: Exception) {
          notes += "Bỏ qua $url: ${e.message?.take(80)}"
          trace.finish(i, "Bỏ qua bài", items = listOf(TraceItem(p["tieu_de"].orEmpty(), url, e.message?.take(120), false)))
        }
      }

      // "Lướt tin": keep every pick (new links only), linked to the card drafted from it when there is one.
      val added = picked.map { p ->
        p to runCatching {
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
      val saved = added.mapNotNull { it.second }
      val waiting = saved.count { it.status == "PENDING" }
      notes += "Lướt tin: thêm ${saved.size} mục" + if (waiting > 0) " ($waiting video chờ duyệt)" else ""
      if (picked.isNotEmpty()) {
        trace.add(
          "feed", "Lướt tin: thêm ${saved.size} mục", "FeedService",
          items = added.map { (p, item) ->
            TraceItem(p["tieu_de"].orEmpty().ifBlank { p["url"].orEmpty() }, p["url"], when {
              item == null -> "đã có, hoặc ngoài danh sách"
              item.status == "PENDING" -> "video chờ duyệt"
              else -> "bài báo, lưu làm nguồn"
            }, item != null)
          },
        )
      }
      row.status = "DONE"
      row.note = (listOf("Tìm thấy ${picked.size} mục, ${fresh.size} bài mới cho thẻ.") + notes + "Token: vào ${meter.inputTokens.get()}, ra ${meter.outputTokens.get()}").joinToString("\n").take(2000)
      trace.add("done", "Xong", text = summary(meter))
      audit.record(null, AgentId.RESEARCHER.name, "research-run", true, "found=${picked.size} drafted=${row.drafted}")
    } catch (e: Exception) {
      log.warn("Research run failed: {}", e.toString())
      row.status = "FAILED"
      row.note = (e.message ?: e.toString()).take(500)
      trace.add("error", "Dừng vì lỗi", text = "${(e.message ?: e.toString()).take(300)}\n${summary(meter)}")
    } finally {
      row.finishedAt = Instant.now()
      row.trace = trace.json()
      runs.save(row)
    }
  }

  private fun summary(m: UsageMeter) =
    "${m.calls.get()} lần gọi Claude · ${m.inputTokens.get()} token vào, ${m.outputTokens.get()} ra · ≈ $" + "%.3f".format(m.costMicros.get() / 1e6)

  /** The search loop: web_search runs on Anthropic's side; the model ends by calling luu_ket_qua. */
  private fun search(meter: UsageMeter, trace: ResearchTrace): List<Map<String, String>> {
    val published = cards.findByStatus("PUBLISHED")
    val draftCards = cards.findByStatus("DRAFT")
    val recent = feed.recentTitles(30)
    val known = published.joinToString("\n") { "- ${it.title}" }
    val drafts = draftCards.joinToString("\n") { "- ${it.title}" }
    val shown = recent.joinToString("\n") { "- $it" }
    val domains = props.curator.allowedHosts + props.research.videoHosts
    // The newer web search (dynamic filtering) exists on Opus/Sonnet 5.x; Haiku 5.5 gets the basic version.
    val basicSearch = claude.researchModel.contains("haiku")
    val fromDay = LocalDate.now(vn).minusDays(14)
    trace.add(
      "context", "Đọc kho để không tìm lại chiêu cũ", "READ_KNOWLEDGE",
      "Nhiệm vụ gửi Claude: tìm bài báo và video cảnh báo thủ đoạn mới từ $fromDay đến ${LocalDate.now(vn)}, bỏ qua chiêu đã có.",
      listOf(
        TraceItem("${published.size} thẻ đã đăng", note = "gửi kèm tên thẻ"),
        TraceItem("${draftCards.size} thẻ nháp", note = "gửi kèm tên thẻ"),
        TraceItem("${recent.size} tin Lướt tin gần đây", note = "để không chọn trùng"),
      ),
    )
    val history = mutableListOf(
      MessageParam.ofUserOfContentBlockParams(
        listOf(
          com.anthropic.models.messages.ContentBlockParam.ofText(
            "Hôm nay là ${LocalDate.now(vn)}. Tìm các bài báo và video cảnh báo thủ đoạn lừa đảo mới trong khoảng 14 ngày gần đây. Bạn có tối đa ${props.research.maxSearches} lượt tìm (tính cả lượt tìm trong code).\n" +
              "<kho_hien_co>\n$known\n$drafts\n</kho_hien_co>\n<da_dang_luot_tin>\n$shown\n</da_dang_luot_tin>",
          ),
        ),
      ),
    )
    var turns = 0
    var nudged = false
    while (turns++ < 6) {
      // Adaptive thinking with a readable summary: the admin tab shows why the agent searched what it did.
      val b = claude.base(Prompts.researcher, 16000, claude.effort("medium"), tier = ClaudeGateway.Tier.RESEARCH).messages(history)
      if (!basicSearch) b.thinking(ThinkingConfigAdaptive.builder().display(ThinkingConfigAdaptive.Display.SUMMARIZED).build())
      if (basicSearch) {
        b.addTool(com.anthropic.models.messages.WebSearchTool20250305.builder().maxUses(props.research.maxSearches).allowedDomains(domains).build())
      } else {
        b.addTool(WebSearchTool20260209.builder().maxUses(props.research.maxSearches).allowedDomains(domains).build())
      }
      val params = b.addTool(saveTool).build()
      val turn = trace.add("turn", "Vòng $turns · ${claude.researchModel.removePrefix("anthropic.")}", done = false)
      val msg = claude.create(params, meter)
      val usage = msg.usage()
      val tokensIn = usage.inputTokens() + usage.cacheReadInputTokens().orElse(0L) + usage.cacheCreationInputTokens().orElse(0L)
      trace.finish(turn, text = "$tokensIn token vào · ${usage.outputTokens()} ra · ${msg.stopReason().map { it.asString() }.orElse("")}")
      trace.reply(msg)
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
        StopReason.END_TURN -> {
          // It answered in text without saving: ask once for the save call, so the searches are not wasted.
          if (nudged) {
            trace.add("error", "Claude dừng mà không gọi luu_ket_qua", text = "Đã nhắc một lần. Không lưu mục nào.")
            return emptyList()
          }
          nudged = true
          trace.add("say", "Nhắc Claude lưu kết quả", "code", "Claude trả lời bằng chữ mà chưa gọi luu_ket_qua: nhắc gọi luu_ket_qua với các mục đã tìm được.")
          history += MessageParam.ofUserOfContentBlockParams(
            listOf(com.anthropic.models.messages.ContentBlockParam.ofText("Hãy gọi luu_ket_qua ngay với các mục phù hợp đã tìm được ở trên. Không tìm thêm.")),
          )
        }
        else -> {
          trace.add("error", "Claude dừng mà không gọi luu_ket_qua", text = "Lý do dừng: ${msg.stopReason().map { it.asString() }.orElse("?")}. Không lưu mục nào.")
          return emptyList()
        }
      }
    }
    trace.add("error", "Hết 6 vòng mà chưa lưu kết quả", text = "Không lưu mục nào.")
    return emptyList()
  }
}
