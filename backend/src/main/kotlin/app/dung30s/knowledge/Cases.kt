package app.dung30s.knowledge

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * A real case a user chose to share, rewritten without names, numbers or links.
 * status: MATCHED (fits a published card), NEW_PATTERN (no card fits: a candidate for a new card), DRAFTED (turned into a draft card).
 */
@Entity
@Table(name = "community_cases")
class CommunityCase(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID?,
  val story: String,
  val signals: String?,
  @Column(name = "card_id") val cardId: String?,
  @Column(name = "match_score") val matchScore: Double?,
  val source: String,
  var status: String,
  val mode: String,
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

interface CommunityCaseRepository : JpaRepository<CommunityCase, UUID> {
  @Query("select c.cardId, count(c) from CommunityCase c where c.cardId is not null and c.createdAt > :since group by c.cardId")
  fun countByCardSince(since: Instant): List<Array<Any>>

  fun findFirstByCardIdOrderByCreatedAtDesc(cardId: String): CommunityCase?
  fun findByStatusOrderByCreatedAtDesc(status: String): List<CommunityCase>
  fun countByUserIdAndCreatedAtAfter(userId: UUID, after: Instant): Long
  fun deleteByUserId(userId: UUID)
}

data class CaseView(val id: UUID, val story: String, val signals: List<String>, val cardId: String?, val cardTitle: String?, val status: String, val mode: String, val at: Instant)

/** Community knowledge built from shared cases: how many people met each scam recently (fed to RAG, the feed and the agent). */
@Service
class CaseStats(private val repo: CommunityCaseRepository) {
  /** card id -> shared cases in the last 30 days. */
  fun recentByCard(): Map<String, Int> =
    repo.countByCardSince(Instant.now().minus(WINDOW_DAYS.toLong(), ChronoUnit.DAYS)).associate { (it[0] as String) to (it[1] as Number).toInt() }

  fun latestStory(cardId: String): String? = repo.findFirstByCardIdOrderByCreatedAtDesc(cardId)?.story

  companion object {
    const val WINDOW_DAYS = 30
    /** A card is "Đang nổi" when at least this many people shared a case of it in the window. */
    const val TRENDING = 3
  }
}
