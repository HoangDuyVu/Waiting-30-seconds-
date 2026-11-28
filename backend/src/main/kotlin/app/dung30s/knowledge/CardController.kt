package app.dung30s.knowledge

import app.dung30s.auth.currentUserIdOrNull
import app.dung30s.common.NotFound
import app.dung30s.profile.ProfileService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/cards")
class CardController(
  private val repo: ScamCardRepository,
  private val retriever: CardRetriever,
  private val profiles: ProfileService,
  private val caseStats: CaseStats,
) {
  /** The news feed. `forMe=true` ranks by the signed-in user's profile; `q` searches. */
  @GetMapping
  fun list(
    @RequestParam(required = false) group: String?,
    @RequestParam(required = false, defaultValue = "false") forMe: Boolean,
    @RequestParam(required = false) q: String?,
  ): List<CardView> {
    val tags = currentUserIdOrNull()?.let { profiles.tagsOf(it) }.orEmpty()
    val seen = caseStats.recentByCard()
    fun CardView.withSeen() = copy(seen = seen[id] ?: 0)
    if (!q.isNullOrBlank()) return retriever.search(q, profileTags = tags, limit = 10).map { it.card.view(it.score).withSeen() }
    if (forMe && tags.isNotEmpty()) return retriever.forProfile(tags, 10).map { it.card.view(it.score).withSeen() }
    // Cards many people met recently ("Đang nổi") come first, then the team's "hot" flag, then the newest.
    return repo.findByStatus("PUBLISHED")
      .filter { group == null || it.group.startsWith(group) || (group == "Sinh viên" && "Sinh viên" in it.targets) }
      .sortedWith(compareByDescending<ScamCard> { (seen[it.id] ?: 0) >= CaseStats.TRENDING }.thenByDescending { it.hot }.thenByDescending { it.createdAt })
      .map { it.view().withSeen() }
  }

  @GetMapping("/{id}")
  fun one(@PathVariable id: String): CardView = repo.findById(id).filter { it.status == "PUBLISHED" }.orElseThrow { NotFound() }.view()
}
