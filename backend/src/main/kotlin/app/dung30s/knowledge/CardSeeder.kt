package app.dung30s.knowledge

import app.dung30s.common.Json
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import java.time.LocalDate

data class CardSeed(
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
  val sourceUrl: String? = null,
  val warnedAt: LocalDate? = null,
  val hot: Boolean = false,
  val icon: String = "alert",
  val sources: List<SourceRef> = emptyList(),
  val tests: List<ReactionTest> = emptyList(),
)

/** Loads the team's cards from resources/data/cards.json on start; cards already in the database are left alone. */
@Component
class CardSeeder(private val repo: ScamCardRepository, private val retriever: CardRetriever, private val feed: FeedService) : ApplicationRunner {
  private val log = LoggerFactory.getLogger(javaClass)

  override fun run(args: ApplicationArguments) {
    val seeds: List<CardSeed> = ClassPathResource("data/cards.json").inputStream.use { Json.mapper.readValue(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, CardSeed::class.java)) }
    val existing = repo.findAll().associateBy { it.id }
    val fresh = seeds.filter { it.id !in existing }.map { it.toEntity() }
    if (fresh.isNotEmpty()) repo.saveAll(fresh)
    // The team's own cards follow the JSON file (the reviewed source of truth); agent-made cards are never touched.
    val refreshed = seeds.mapNotNull { s -> existing[s.id]?.takeIf { it.createdBy == "team" }?.also { s.copyInto(it) } }
    if (refreshed.isNotEmpty()) repo.saveAll(refreshed)
    log.info("Scam cards: {} seeded, {} refreshed, {} total", fresh.size, refreshed.size, repo.count())
    retriever.rebuild()
    feed.seedFromCards()
    feed.seedCurated()
  }
}

fun CardSeed.toEntity(status: String = "PUBLISHED", createdBy: String = "team") = ScamCard(
  id = id, title = title, group = group, summary = summary,
  targetsJson = Json.write(targets), stepsJson = Json.write(steps), phrasesJson = Json.write(phrases), signalsJson = Json.write(signals),
  verify = verify, sourceName = sourceName, sourceUrl = sourceUrl, warnedAt = warnedAt, hot = hot, icon = icon,
  status = status, createdBy = createdBy,
  sourcesJson = sources.takeIf { it.isNotEmpty() }?.let(Json::write), testsJson = tests.takeIf { it.isNotEmpty() }?.let(Json::write),
)

fun CardSeed.copyInto(c: ScamCard) {
  c.title = title; c.group = group; c.summary = summary
  c.targetsJson = Json.write(targets); c.stepsJson = Json.write(steps); c.phrasesJson = Json.write(phrases); c.signalsJson = Json.write(signals)
  c.verify = verify; c.sourceName = sourceName; c.sourceUrl = sourceUrl; c.warnedAt = warnedAt; c.hot = hot; c.icon = icon
  c.sourcesJson = sources.takeIf { it.isNotEmpty() }?.let(Json::write); c.testsJson = tests.takeIf { it.isNotEmpty() }?.let(Json::write)
}
