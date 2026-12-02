package app.dung30s.security

import app.dung30s.common.ApiException
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID

// ---------------------------------------------------------------- people: role-based access control

enum class Role { GUEST, USER, ADMIN }

enum class Permission {
  CHECK_MESSAGE, TAKE_QUIZ, REPORT_SCAM, SHARE_CASE, VIEW_OWN_DATA, DELETE_OWN_DATA,
  REVIEW_DRAFTS, PUBLISH_CARD, RUN_RESEARCH, VIEW_AUDIT,
}

/**
 * Who may do what. Everything a user does is limited to their own data (every query is filtered by the signed-in
 * user's id); the team-only permissions sit with ADMIN. Writes that feed shared data (reports, shared cases) also have
 * a daily cap per role, see [RoleLimits].
 */
object Rbac {
  private val base = setOf(Permission.CHECK_MESSAGE, Permission.TAKE_QUIZ, Permission.REPORT_SCAM, Permission.SHARE_CASE, Permission.VIEW_OWN_DATA, Permission.DELETE_OWN_DATA)
  val MATRIX: Map<Role, Set<Permission>> = mapOf(
    Role.GUEST to base,
    Role.USER to base,
    Role.ADMIN to Permission.entries.toSet(),
  )

  fun currentRole(): Role {
    val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt ?: throw ApiException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập", "auth")
    if (jwt.getClaim<Boolean>("guest") == true) return Role.GUEST
    return if (jwt.getClaimAsString("role") == "ADMIN") Role.ADMIN else Role.USER
  }

  fun can(p: Permission, role: Role = currentRole()): Boolean = p in MATRIX.getValue(role)

  fun require(p: Permission) {
    if (!can(p)) throw ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền làm việc này", "forbidden")
  }
}

/** Daily caps on writes into shared data, per role. Guests get less so throwaway accounts cannot flood the store. */
object RoleLimits {
  fun reportsPerDay(role: Role) = when (role) { Role.GUEST -> 10; Role.USER -> 30; Role.ADMIN -> 500 }
  fun casesPerDay(role: Role) = when (role) { Role.GUEST -> 3; Role.USER -> 10; Role.ADMIN -> 100 }
  /** Links suggested for "Lướt tin"; each one costs a screening call, so the cap stays small. */
  fun suggestionsPerDay(role: Role) = when (role) { Role.GUEST -> 2; Role.USER -> 5; Role.ADMIN -> 100 }
}

// ---------------------------------------------------------------- agents: least privilege per agent

/** What an agent may touch. There is no capability for raw database access or for publishing: those do not exist for agents. */
enum class Capability {
  /** Read the reviewed scam cards (RAG) and the offline rule detector / link checker. */
  READ_KNOWLEDGE,

  /** Read the signed-in user's own profile and past results. */
  READ_OWN_PROFILE,

  /** Look up community reports by value (counts only, never who reported). */
  READ_COMMUNITY,

  /** Record evidence / finish the investigation inside the current request. */
  RECORD_EVIDENCE,

  /** Save reports for the signed-in user (done by code after the model's output is checked). */
  WRITE_OWN_REPORT,

  /** Save an anonymized case the user agreed to share. */
  WRITE_CASE,

  /** Create DRAFT scam cards. A person publishes. */
  WRITE_DRAFT_CARD,

  /** Fetch pages from the fixed list of official and press sites. */
  WEB_FETCH_ALLOWLIST,

  /** Search the web, restricted to the same list of sites. */
  WEB_SEARCH_ALLOWLIST,
}

enum class AgentId(val caps: Set<Capability>) {
  INVESTIGATOR(setOf(Capability.READ_KNOWLEDGE, Capability.READ_OWN_PROFILE, Capability.READ_COMMUNITY, Capability.RECORD_EVIDENCE)),
  ADVISOR(emptySet()),
  RECOVERY(emptySet()),
  DRILL(emptySet()),
  QUIZ_WRITER(setOf(Capability.READ_KNOWLEDGE)),
  REPORT_TAKER(setOf(Capability.WRITE_OWN_REPORT)),
  CASE_WRITER(setOf(Capability.READ_KNOWLEDGE, Capability.WRITE_CASE)),
  CURATOR(setOf(Capability.READ_KNOWLEDGE, Capability.WEB_FETCH_ALLOWLIST, Capability.WRITE_DRAFT_CARD)),
  RESEARCHER(setOf(Capability.READ_KNOWLEDGE, Capability.WEB_SEARCH_ALLOWLIST, Capability.WEB_FETCH_ALLOWLIST, Capability.WRITE_DRAFT_CARD)),
  /** Screens what users suggest for "Lướt tin": reads the cards to link one, gives a verdict; code saves, a person approves. */
  SCREENER(setOf(Capability.READ_KNOWLEDGE)),
}

/**
 * The tool allow-list. Every tool call a model makes is checked here before it runs; a call outside the agent's
 * capabilities is refused (the model gets an error result) and logged. The agent chooses its tools itself; nothing in
 * the user's message can add a tool or a capability.
 */
@Service
class AgentPolicy(private val audit: AuditService) {
  companion object {
    val TOOL_NEEDS: Map<String, Capability> = mapOf(
      "ghi_noi_dung_anh" to Capability.RECORD_EVIDENCE,
      "quet_dau_hieu" to Capability.READ_KNOWLEDGE,
      "tim_the_chieu_tro" to Capability.READ_KNOWLEDGE,
      "kiem_tra_link" to Capability.READ_KNOWLEDGE,
      "kiem_tra_tai_khoan" to Capability.READ_COMMUNITY,
      "xem_ho_so_nguoi_dung" to Capability.READ_OWN_PROFILE,
      "ghi_bang_chung" to Capability.RECORD_EVIDENCE,
      "ket_thuc_dieu_tra" to Capability.RECORD_EVIDENCE,
      "khong_lien_quan" to Capability.RECORD_EVIDENCE,
      "web_search" to Capability.WEB_SEARCH_ALLOWLIST,
      "web_fetch" to Capability.WEB_FETCH_ALLOWLIST,
      "luu_ket_qua" to Capability.WRITE_DRAFT_CARD,
    )

    fun allows(agent: AgentId, tool: String): Boolean = TOOL_NEEDS[tool]?.let { it in agent.caps } ?: false
  }

  /** Checks one tool call; logs refusals. Unknown tools are always refused. */
  fun checkTool(agent: AgentId, tool: String, userId: UUID?): Boolean {
    val ok = allows(agent, tool)
    if (!ok) audit.record(userId, agent.name, "tool:$tool", false, "tool outside the agent's allow-list")
    return ok
  }

  /** For writes done by code on an agent's behalf. */
  fun require(agent: AgentId, cap: Capability, userId: UUID?) {
    if (cap !in agent.caps) {
      audit.record(userId, agent.name, "cap:$cap", false, "capability not granted")
      throw ApiException(HttpStatus.FORBIDDEN, "Thao tác không được phép", "forbidden")
    }
  }
}

// ---------------------------------------------------------------- audit log

@Entity
@Table(name = "audit_log")
class AuditEntry(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID?,
  val actor: String,
  val action: String,
  val allowed: Boolean,
  val detail: String?,
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

interface AuditRepository : JpaRepository<AuditEntry, UUID> {
  fun findAllByOrderByCreatedAtDesc(page: org.springframework.data.domain.Pageable): List<AuditEntry>
  fun countByAllowedFalseAndCreatedAtAfter(after: Instant): Long
  fun countByCreatedAtAfter(after: Instant): Long
  fun deleteByUserId(userId: UUID)
}

data class AuditView(val total24h: Long, val blocked24h: Long, val recent: List<AuditEntry>)

/** Observability: guard decisions, refused tool calls and agent writes. Details hold rule names, never message text. */
@Service
class AuditService(private val repo: AuditRepository) {
  private val log = LoggerFactory.getLogger(javaClass)

  fun record(userId: UUID?, actor: String, action: String, allowed: Boolean, detail: String? = null) {
    try {
      repo.save(AuditEntry(userId = userId, actor = actor.take(40), action = action.take(80), allowed = allowed, detail = detail?.take(500)))
    } catch (e: Exception) {
      log.warn("Audit write failed: {}", e.toString())
    }
    if (!allowed) log.info("Blocked {} {} for {}: {}", actor, action, userId, detail)
  }

  fun guardDecision(userId: UUID?, where: String, v: Verdict) {
    if (v.findings.isEmpty()) return
    record(userId, "guard", "input:$where", !v.blocked, v.findings.joinToString { "${it.risk}:${it.rule}" })
  }

  fun view(limit: Int = 100): AuditView {
    val day = Instant.now().minusSeconds(86_400)
    return AuditView(repo.countByCreatedAtAfter(day), repo.countByAllowedFalseAndCreatedAtAfter(day), repo.findAllByOrderByCreatedAtDesc(PageRequest.of(0, limit.coerceIn(1, 500))))
  }
}
