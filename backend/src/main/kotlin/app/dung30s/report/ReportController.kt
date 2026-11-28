package app.dung30s.report

import app.dung30s.security.InputGuard
import app.dung30s.security.Permission
import app.dung30s.security.Rbac
import app.dung30s.security.RoleLimits
import app.dung30s.ai.ExtractResult
import app.dung30s.ai.IntakeResult
import app.dung30s.ai.ReportAgent
import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.knowledge.ReportLookup
import app.dung30s.knowledge.ReportService
import app.dung30s.knowledge.SavedReport
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class ReportRequest(val value: String)
/** `ai=false`: offline extraction only (quick chips after a check). `force`: treat the chat message as a report. */
data class TextRequest(val text: String, val ai: Boolean = true, val force: Boolean = false)
data class ReportItem(val kind: String, val value: String, val bank: String? = null)
data class BatchRequest(val items: List<ReportItem>, val source: String = "form")

/**
 * Community reports of scam phone numbers, bank accounts and links.
 * - `/intake`: the chat; the agent decides whether a message is a report and saves what it names.
 * - `/extract` + `/batch`: the report form; the agent finds the values, the user ticks and sends them.
 * - `DELETE /{id}`: Undo, for the user's own reports only.
 */
@RestController
@RequestMapping("/api/reports")
class ReportController(
  private val service: ReportService,
  private val agent: ReportAgent,
  private val usage: UsageService,
  private val guard: InputGuard,
  private val chats: app.dung30s.chat.ChatSessions,
) {
  @PostMapping
  fun add(@RequestBody body: ReportRequest): ReportLookup = service.add(body.value, currentUserId())

  @PostMapping("/lookup")
  fun lookup(@RequestBody body: ReportRequest): ReportLookup = service.lookup(body.value)

  @PostMapping("/intake")
  fun intake(@RequestBody body: TextRequest): IntakeResult = metered { userId, meter ->
    chats.checkMessage(body.text)
    service.ensureDailyCap(userId, 1, RoleLimits.reportsPerDay(Rbac.currentRole()))
    agent.intake(userId, body.text, meter, body.force)
  }

  @PostMapping("/extract")
  fun extract(@RequestBody body: TextRequest): ExtractResult {
    if (body.text.isBlank()) throw BadInput("Dán số, link hoặc đoạn chat nhé")
    if (body.text.length > 4000) throw BadInput("Đoạn chat quá dài, hãy dán phần có số hoặc link")
    guard.enforce(currentUserId(), "report-form", body.text)
    return metered { _, meter -> agent.extract(body.text, meter, body.ai) }
  }

  @PostMapping("/batch")
  fun batch(@RequestBody body: BatchRequest): List<SavedReport> {
    if (body.items.isEmpty() || body.items.size > 10) throw BadInput("Chọn từ 1 đến 10 mục")
    val userId = currentUserId()
    Rbac.require(Permission.REPORT_SCAM)
    service.ensureDailyCap(userId, body.items.size, RoleLimits.reportsPerDay(Rbac.currentRole()))
    val source = body.source.takeIf { it in setOf("form", "check", "chat") } ?: "form"
    return body.items.map { service.save(userId, it.kind, it.value, it.bank, source) }
  }

  @DeleteMapping("/{id}")
  fun undo(@PathVariable id: UUID): Map<String, Boolean> {
    service.remove(currentUserId(), id)
    return mapOf("removed" to true)
  }

  @GetMapping("/mine")
  fun mine(): List<SavedReport> = service.mine(currentUserId())

  /** The agent's model calls go on the user's token ledger but do not use up one of their daily checks. */
  private fun <T> metered(block: (UUID, UsageMeter) -> T): T {
    val userId = currentUserId()
    val meter = UsageMeter()
    val out = block(userId, meter)
    if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)
    return out
  }
}
