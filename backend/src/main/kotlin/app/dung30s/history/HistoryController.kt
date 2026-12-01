package app.dung30s.history

import app.dung30s.auth.currentUserId
import app.dung30s.check.CheckResult
import app.dung30s.common.NotFound
import app.dung30s.security.Permission
import app.dung30s.security.Rbac
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/history")
class HistoryController(private val history: HistoryService) {
  /** Reopens a past result from the history. Only the signed-in user's own records. */
  @GetMapping("/{id}")
  fun result(@PathVariable id: UUID): CheckResult {
    Rbac.require(Permission.VIEW_OWN_DATA)
    return history.result(currentUserId(), id) ?: throw NotFound("Lượt này chưa lưu chi tiết")
  }
}
