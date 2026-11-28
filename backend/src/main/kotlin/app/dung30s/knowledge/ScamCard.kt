package app.dung30s.knowledge

import app.dung30s.common.Json
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.time.LocalDate

@Entity
@Table(name = "scam_cards")
class ScamCard(
  @Id val id: String,
  var title: String,
  @Column(name = "grp") var group: String,
  var summary: String,
  @Column(name = "targets_json") var targetsJson: String,
  @Column(name = "steps_json") var stepsJson: String,
  @Column(name = "phrases_json") var phrasesJson: String,
  @Column(name = "signals_json") var signalsJson: String,
  var verify: String,
  @Column(name = "source_name") var sourceName: String,
  @Column(name = "source_url") var sourceUrl: String?,
  @Column(name = "warned_at") var warnedAt: LocalDate?,
  var hot: Boolean,
  var icon: String,
  /** DRAFT cards come from the curator agent and wait for a person; only PUBLISHED cards are served or retrieved. */
  var status: String = "PUBLISHED",
  @Column(name = "created_by") var createdBy: String = "team",
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
  @Column(name = "sources_json") var sourcesJson: String? = null,
  @Column(name = "tests_json") var testsJson: String? = null,
) {
  val targets: List<String> get() = Json.stringList(targetsJson)
  val steps: List<String> get() = Json.stringList(stepsJson)
  val phrases: List<String> get() = Json.stringList(phrasesJson)
  val signals: List<String> get() = Json.stringList(signalsJson)
  val sources: List<SourceRef> get() = sourcesJson?.let { parseList<SourceRef>(it) }
    ?: listOfNotNull(sourceUrl?.let { SourceRef(sourceName, sourceName, it, warnedAt?.toString()) })
  val tests: List<ReactionTest> get() = testsJson?.let { parseList<ReactionTest>(it) }.orEmpty()

  fun view(score: Double? = null) = CardView(id, title, group, summary, targets, steps, phrases, signals, verify, sourceName, sourceUrl, warnedAt, hot, icon, status, score, sources = sources, tests = tests)
}

/** Where a warning was published: issuing body, article title, link, date (yyyy-mm-dd or null). Checked by hand. */
private inline fun <reified T> parseList(json: String): List<T> =
  Json.mapper.readValue(json, Json.mapper.typeFactory.constructCollectionType(List::class.java, T::class.java))

data class SourceRef(val org: String, val title: String, val url: String, val date: String? = null)

/** A message the user can send to test the other person, and how a scammer typically reacts to it. */
data class ReactionTest(val say: String, val ifScam: String)

data class CardView(
  val id: String,
  val title: String,
  val group: String,
  val summary: String,
  val targets: List<String>,
  val steps: List<String>,
  val phrases: List<String>,
  val signals: List<String>,
  val verify: String,
  val sourceName: String,
  val sourceUrl: String?,
  val warnedAt: LocalDate?,
  val hot: Boolean,
  val icon: String,
  val status: String,
  val relevance: Double? = null,
  /** People who shared a real case of this scam in the last 30 days (community data). */
  val seen: Int = 0,
  val sources: List<SourceRef> = emptyList(),
  val tests: List<ReactionTest> = emptyList(),
)

interface ScamCardRepository : JpaRepository<ScamCard, String> {
  fun findByStatus(status: String): List<ScamCard>
}
