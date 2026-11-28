package app.dung30s.admin

import app.dung30s.security.AuditService
import app.dung30s.security.Permission
import app.dung30s.security.Rbac
import app.dung30s.ai.CardCuratorAgent
import app.dung30s.auth.currentUserId
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DraftRequest(val text: String? = null, val url: String? = null)

/** Team-only: the card-curator agent drafts, a person publishes. */
@RestController
@RequestMapping("/api/admin/cards")
class AdminController(private val curator: CardCuratorAgent, private val usage: UsageService, private val audit: AuditService) {
  @GetMapping("/drafts")
  fun drafts(): List<app.dung30s.knowledge.CardView> {
    Rbac.require(Permission.REVIEW_DRAFTS)
    return curator.drafts()
  }

  @PostMapping("/draft")
  fun draft(@RequestBody body: DraftRequest): CardCuratorAgent.DraftResult {
    Rbac.require(Permission.REVIEW_DRAFTS)
    val meter = UsageMeter()
    val result = curator.draft(body.text, body.url, meter)
    usage.record(currentUserId(), meter, countAction = false)
    return result
  }

  @PostMapping("/{id}/publish")
  fun publish(@PathVariable id: String): app.dung30s.knowledge.CardView {
    // Publishing is a human decision: no agent holds this permission.
    Rbac.require(Permission.PUBLISH_CARD)
    audit.record(currentUserId(), "admin", "publish:$id", true)
    return curator.publish(id).view()
  }
}

data class NewPatternView(val id: java.util.UUID, val story: String, val signals: List<String>, val at: java.time.Instant)

/**
 * Team-only operations around the agents: run the research agent, read the audit log, and turn shared cases that fit
 * no card ("chiêu mới từ cộng đồng") into draft cards. Each action checks its own permission.
 */
@RestController
@RequestMapping("/api/admin")
class AdminOpsController(
  private val research: app.dung30s.ai.ResearchAgent,
  private val audit: AuditService,
  private val cases: app.dung30s.knowledge.CommunityCaseRepository,
  private val curator: CardCuratorAgent,
  private val usage: UsageService,
) {
  @GetMapping("/research")
  fun runs(): List<app.dung30s.ai.ResearchRun> {
    Rbac.require(Permission.RUN_RESEARCH)
    return research.recent()
  }

  @PostMapping("/research/run")
  fun run(): app.dung30s.ai.ResearchRun {
    Rbac.require(Permission.RUN_RESEARCH)
    audit.record(currentUserId(), "admin", "research-run-request", true)
    return research.start("admin")
  }

  @GetMapping("/audit")
  fun audit(): app.dung30s.security.AuditView {
    Rbac.require(Permission.VIEW_AUDIT)
    return audit.view(100)
  }

  @GetMapping("/cases/new")
  fun newPatterns(): List<NewPatternView> {
    Rbac.require(Permission.REVIEW_DRAFTS)
    return cases.findByStatusOrderByCreatedAtDesc("NEW_PATTERN").take(30).map { NewPatternView(it.id, it.story, it.signals?.split(',').orEmpty(), it.createdAt) }
  }

  @PostMapping("/cases/{id}/draft")
  fun caseToDraft(@PathVariable id: java.util.UUID): CardCuratorAgent.DraftResult {
    Rbac.require(Permission.REVIEW_DRAFTS)
    val c = cases.findById(id).orElseThrow { app.dung30s.common.NotFound("Không tìm thấy") }
    val meter = UsageMeter()
    val r = curator.draft("Ca thực tế người dùng chia sẻ (đã ẩn danh):\n${c.story}", null, meter)
    c.status = "DRAFTED"
    cases.save(c)
    usage.record(currentUserId(), meter, countAction = false)
    return r
  }
}
