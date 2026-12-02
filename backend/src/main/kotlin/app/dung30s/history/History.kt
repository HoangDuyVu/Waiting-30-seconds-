package app.dung30s.history

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import app.dung30s.common.Json
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID

/** The outcome of a check or a Giờ vàng case. Never the message itself. */
@Entity
@Table(name = "check_records")
class CheckRecord(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID,
  val kind: String,
  @Column(name = "risk_level") val level: Int,
  val score: Int,
  @Column(name = "signal_codes") val signalCodes: String,
  @Column(name = "card_id") val cardId: String?,
  val title: String,
  @Column(name = "input_tokens") val inputTokens: Long,
  @Column(name = "output_tokens") val outputTokens: Long,
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
  /** The result as shown, for reopening it from the history (see [app.dung30s.check.CheckService.storable]). */
  @Column(name = "result_json") val resultJson: String? = null,
)

interface CheckRecordRepository : JpaRepository<CheckRecord, UUID> {
  fun findTop20ByUserIdOrderByCreatedAtDesc(userId: UUID): List<CheckRecord>

  fun deleteByUserId(userId: UUID)

  fun findByKind(kind: String): List<CheckRecord>

  fun findByIdAndUserId(id: UUID, userId: UUID): CheckRecord?

  /** How many other people had a message matched to this scam card since [after] (one per person, nothing else read). */
  @org.springframework.data.jpa.repository.Query("select count(distinct r.userId) from CheckRecord r where r.cardId = :cardId and r.createdAt > :after and r.userId <> :me")
  fun countOtherUsersByCardSince(cardId: String, after: Instant, me: UUID): Long
}

/** [hasResult]: the full result was saved and can be reopened. */
data class HistoryItem(val id: UUID, val kind: String, val level: Int, val title: String, val signals: List<String>, val at: Instant, val hasResult: Boolean = false)

@Service
class HistoryService(private val repo: CheckRecordRepository) {
  fun recent(userId: UUID): List<HistoryItem> = repo.findTop20ByUserIdOrderByCreatedAtDesc(userId).map {
    HistoryItem(it.id, it.kind, it.level, it.title, it.signalCodes.split(',').filter(String::isNotBlank), it.createdAt, it.resultJson != null)
  }

  /** A saved result of this user's, or null (someone else's, a Giờ vàng case, or saved before results were kept). */
  fun result(userId: UUID, id: UUID): app.dung30s.check.CheckResult? =
    repo.findByIdAndUserId(id, userId)?.resultJson?.let { Json.read<app.dung30s.check.CheckResult>(it) }

  /** For the agent's user-context tool: what this user ran into before. */
  fun summary(userId: UUID): String {
    val items = recent(userId).take(5)
    if (items.isEmpty()) return "Chưa có lần kiểm tra nào trước đây."
    return items.joinToString("\n") { "- ${it.title}: mức ${it.level}, dấu hiệu ${it.signals.joinToString().ifEmpty { "không" }}" }
  }
}
