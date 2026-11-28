package app.dung30s.report

import app.dung30s.ai.CaseAgent
import app.dung30s.auth.currentUserId
import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.common.NotFound
import app.dung30s.knowledge.CaseView
import app.dung30s.knowledge.CommunityCaseRepository
import app.dung30s.security.InputGuard
import app.dung30s.security.Permission
import app.dung30s.security.Rbac
import app.dung30s.security.RoleLimits
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.http.HttpStatus
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

data class ShareRequest(val text: String, val source: String = "golden")

/**
 * Sharing a real case, anonymized, to warn others. Only on the user's explicit tap; the saved story is shown back
 * with an Undo. A user sees and deletes only their own cases.
 */
@RestController
@RequestMapping("/api/cases")
class CaseController(
  private val agent: CaseAgent,
  private val repo: CommunityCaseRepository,
  private val guard: InputGuard,
  private val usage: UsageService,
) {
  @PostMapping
  fun share(@RequestBody body: ShareRequest): CaseView {
    val userId = currentUserId()
    Rbac.require(Permission.SHARE_CASE)
    if (body.text.isBlank()) throw BadInput("Chưa có nội dung để chia sẻ")
    guard.enforce(userId, "case", body.text)
    val cap = RoleLimits.casesPerDay(Rbac.currentRole())
    if (repo.countByUserIdAndCreatedAtAfter(userId, Instant.now().minusSeconds(86_400)) >= cap) {
      throw ApiException(HttpStatus.TOO_MANY_REQUESTS, "Hôm nay bạn đã chia sẻ đủ rồi, cảm ơn bạn!", "quota")
    }
    val source = body.source.takeIf { it in setOf("golden", "check", "chat") } ?: "golden"
    val meter = UsageMeter()
    val view = agent.share(userId, body.text, source, meter)
    if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)
    return view
  }

  @DeleteMapping("/{id}")
  @Transactional
  fun undo(@PathVariable id: UUID): Map<String, Boolean> {
    val c = repo.findById(id).orElseThrow { NotFound("Không tìm thấy") }
    if (c.userId != currentUserId()) throw NotFound("Không tìm thấy")
    repo.delete(c)
    return mapOf("removed" to true)
  }
}
