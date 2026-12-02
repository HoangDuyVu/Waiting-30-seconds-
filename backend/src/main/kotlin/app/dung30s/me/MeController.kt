package app.dung30s.me

import app.dung30s.ai.ClaudeGateway
import app.dung30s.auth.UserRepository
import app.dung30s.auth.UserView
import app.dung30s.auth.currentUserId
import app.dung30s.auth.view
import app.dung30s.common.NotFound
import app.dung30s.history.CheckRecordRepository
import app.dung30s.history.HistoryItem
import app.dung30s.history.HistoryService
import app.dung30s.knowledge.ReportRepository
import app.dung30s.learn.LearnService
import app.dung30s.profile.Assessment
import app.dung30s.profile.ProfileService
import app.dung30s.usage.UsageDayRepository
import app.dung30s.usage.UsageService
import app.dung30s.usage.UsageView
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Per-message chat limits, so the app can show them before sending. */
data class ChatLimits(val maxChars: Int, val maxImages: Int, val maxImageKb: Int, val maxTurns: Int)

data class RenameRequest(val name: String = "")
data class PasswordRequest(@field:NotBlank(message = "Cần mật khẩu hiện tại") val current: String, @field:NotBlank(message = "Cần mật khẩu mới") val next: String)
data class DeleteAccountRequest(@field:NotBlank(message = "Cần mật khẩu") val password: String)

/** [locked]: a shared login (the judges' account), whose password and existence the app does not let anyone change. */
data class MeView(val user: UserView, val usage: UsageView, val profile: Assessment?, val history: List<HistoryItem>, val aiMode: String, val limits: ChatLimits, val locked: Boolean)

@RestController
@RequestMapping("/api")
class MeController(
  private val users: UserRepository,
  private val usage: UsageService,
  private val profiles: ProfileService,
  private val history: HistoryService,
  private val records: CheckRecordRepository,
  private val reports: ReportRepository,
  private val claude: ClaudeGateway,
  private val learn: LearnService,
  private val pets: app.dung30s.pet.PetService,
  private val audit: app.dung30s.security.AuditRepository,
  private val cases: app.dung30s.knowledge.CommunityCaseRepository,
  private val props: app.dung30s.config.AppProperties,
  private val chats: app.dung30s.chat.ChatSessions,
  private val suggestions: app.dung30s.knowledge.FeedSuggestService,
  private val auth: app.dung30s.auth.AuthService,
) {
  @GetMapping("/me")
  fun me(): MeView {
    val id = currentUserId()
    val user = users.findById(id).orElseThrow { NotFound("Tài khoản không còn") }
    return MeView(user.view(), usage.view(id), profiles.get(id), history.recent(id), if (claude.enabled) "ai" else "rules", props.chat.let { ChatLimits(it.maxChars, it.maxImages, it.maxImageKb, it.maxTurns) }, user.email != null && user.email in props.auth.lockedEmails.map { it.lowercase() })
  }

  @PutMapping("/me/name")
  fun rename(@RequestBody body: RenameRequest) = auth.rename(currentUserId(), body.name)

  /** Returns a fresh token for this device; other devices are signed out. */
  @PutMapping("/me/password")
  fun password(@Valid @RequestBody body: PasswordRequest) = auth.changePassword(currentUserId(), body.current, body.next)

  /** Deletes the account and everything [wipe] deletes. Needs the password. */
  @DeleteMapping("/me")
  @Transactional
  fun deleteAccount(@Valid @RequestBody body: DeleteAccountRequest): Map<String, Boolean> {
    val user = auth.confirmDelete(currentUserId(), body.password)
    wipeData(user.id)
    auth.delete(user)
    return mapOf("deleted" to true)
  }

  /** Deletes the user's history, profile, reports, reading progress, Tofu's points and feed suggestions not yet published. The daily usage count stays so the quota is fair. */
  @DeleteMapping("/me/data")
  @Transactional
  fun wipe(): Map<String, Boolean> {
    wipeData(currentUserId())
    return mapOf("deleted" to true)
  }

  private fun wipeData(id: java.util.UUID) {
    records.deleteByUserId(id)
    reports.deleteByUserId(id)
    profiles.delete(id)
    learn.deleteFor(id)
    pets.deleteFor(id)
    audit.deleteByUserId(id)
    cases.deleteByUserId(id)
    chats.forget(id)
    suggestions.forget(id)
  }
}

data class AiStats(val provider: String, val model: String, val actions: Long, val llmCalls: Long, val avgTokensPerAction: Long, val avgCostPerActionUsd: Double, val totalCostUsd: Double)

@RestController
@RequestMapping("/api/stats")
class StatsController(private val repo: UsageDayRepository, private val claude: ClaudeGateway) {
  /** Average AI cost per user action, for the slides. Aggregated, no personal data. */
  @GetMapping("/ai")
  fun ai(): AiStats {
    val row = repo.totals().firstOrNull() ?: arrayOf<Any>(0, 0, 0, 0, 0)
    fun n(i: Int) = (row[i] as Number).toLong()
    val actions = n(0)
    val tokens = n(1) + n(2)
    return AiStats(
      if (claude.enabled) "anthropic" else "rules", claude.model, actions, n(4),
      if (actions == 0L) 0 else tokens / actions,
      if (actions == 0L) 0.0 else n(3) / 1_000_000.0 / actions,
      n(3) / 1_000_000.0,
    )
  }
}
