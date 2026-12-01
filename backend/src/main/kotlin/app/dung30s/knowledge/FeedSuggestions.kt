package app.dung30s.knowledge

import app.dung30s.ai.Suggestion
import app.dung30s.ai.SuggestionScreener
import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.common.QuotaExceeded
import app.dung30s.config.AppProperties
import app.dung30s.security.AuditService
import app.dung30s.security.InputGuard
import app.dung30s.security.Rbac
import app.dung30s.security.RoleLimits
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class SuggestRequest(val url: String, val note: String? = null)

/** A suggestion as its author sees it: where it stands and, when it was filtered out, why. */
data class SuggestionView(
  val id: UUID,
  val url: String,
  val title: String,
  val kind: String,
  val host: String,
  /** PENDING (waits for the team), LIVE, HIDDEN (the team passed on it) or REJECTED (the screening filtered it out). */
  val status: String,
  val message: String,
  val at: Instant,
)

/** Turns what a user pasted into a link we can work with; null when it is not a web link at all. */
object SuggestLinks {
  fun normalize(raw: String): String? {
    var u = raw.trim().take(1000)
    if (u.isEmpty() || u.any { it.isWhitespace() }) return null
    val scheme = Regex("^https?://", RegexOption.IGNORE_CASE).find(u)
    u = if (scheme == null) "https://$u" else scheme.value.lowercase() + u.substring(scheme.value.length)
    val host = FeedLinks.host(u) ?: return null
    return if (host.contains('.')) u else null
  }
}

/**
 * Users suggest articles and videos for "Lướt tin". Code checks the link and the daily cap, the screening agent gives a
 * first verdict, and the suggestion is stored: PENDING for the team when the agent keeps it, REJECTED when it filters it
 * out (the team can still overrule). Nothing a user suggests shows in the feed until a team member approves it.
 */
@Service
class FeedSuggestService(
  private val repo: ScamFeedItemRepository,
  private val feed: FeedService,
  private val screener: SuggestionScreener,
  private val props: AppProperties,
  private val guard: InputGuard,
  private val usage: UsageService,
  private val audit: AuditService,
) {
  private val vn = ZoneId.of("Asia/Ho_Chi_Minh")

  fun suggest(userId: UUID, body: SuggestRequest): SuggestionView {
    val url = SuggestLinks.normalize(body.url) ?: throw BadInput("Bạn dán đường link của bài báo hoặc video nhé")
    val note = body.note?.trim()?.take(300)?.ifBlank { null }
    guard.enforce(userId, "feed-suggest", listOfNotNull(url, note).joinToString("\n"))

    val today = LocalDate.now(vn).atStartOfDay(vn).toInstant()
    val cap = RoleLimits.suggestionsPerDay(Rbac.currentRole())
    if (repo.countBySuggestedByAndFoundAtAfter(userId, today) >= cap) {
      throw QuotaExceeded("Hôm nay bạn đã đề xuất $cap tin. Mai gửi tiếp nhé!")
    }

    val host = FeedLinks.host(url)!!
    val video = FeedLinks.video(url)
    if (video == null && FeedLinks.hostAllowed(host, props.research.videoHosts)) {
      throw BadInput("Bạn gửi link đầy đủ của video nhé, dạng youtube.com/watch?v=… hoặc tiktok.com/@kênh/video/…")
    }
    val existing = repo.findByUrl(url) ?: video?.let { repo.findFirstByEmbedUrl(it.embedUrl) }
    if (existing != null) {
      throw BadInput(if (existing.status == "LIVE") "Tin này đã có trong Lướt tin rồi. Cảm ơn bạn!" else "Tin này đã có người đề xuất, đang được xem xét.")
    }

    // What we can learn without opening an unknown page: a video's oEmbed, or an allow-listed article's og tags.
    val meta = if (video != null) feed.oembed(video.platform, url) else feed.articleMeta(url, host)
    val s = Suggestion(
      url = url, host = host, kind = video?.kind ?: "ARTICLE",
      title = meta["title"]?.trim()?.ifBlank { null }, author = meta["author_name"]?.trim()?.ifBlank { null }, note = note,
    )
    val meter = UsageMeter()
    val screening = screener.screen(userId, s, meter)
    if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)

    val item = runCatching {
      repo.save(
        ScamFeedItem(
          kind = s.kind,
          title = (screening.title ?: s.title ?: host).take(300),
          hook = screening.hook?.take(400),
          url = url, host = host,
          sourceName = (s.author ?: FeedLinks.nameOf(host)).take(200),
          thumbnail = video?.thumbnail ?: meta["thumbnail_url"] ?: meta["image"],
          embedUrl = video?.embedUrl, publishedOn = null,
          cardId = screening.cardId ?: feed.cardForUrl(url),
          status = if (screening.verdict == "REJECT") "REJECTED" else "PENDING",
          foundBy = "user", suggestedBy = userId, suggestNote = note,
          screenVerdict = screening.verdict, screenReason = screening.reason.take(300), screenBy = screening.by,
        ),
      )
    }.getOrElse { throw BadInput("Tin này vừa có người đề xuất, đang được xem xét.") } // same link sent twice at once
    audit.record(userId, "SCREENER", "feed-suggest:${item.id}", true, "verdict=${screening.verdict} by=${screening.by}")
    return view(item)
  }

  /**
   * "Xóa dữ liệu của tôi": suggestions that never went live are deleted; a published one stays in the feed (it is a
   * public link) but no longer names who suggested it or what they wrote.
   */
  fun forget(userId: UUID) {
    val mine = repo.findAllBySuggestedBy(userId)
    repo.deleteAll(mine.filter { it.status != "LIVE" })
    mine.filter { it.status == "LIVE" }.forEach { it.suggestedBy = null; it.suggestNote = null; repo.save(it) }
  }

  fun mine(userId: UUID): List<SuggestionView> = repo.findTop30BySuggestedByOrderByFoundAtDesc(userId).map(::view)

  private fun view(i: ScamFeedItem) = SuggestionView(i.id, i.url, i.title, i.kind, i.host, i.status, message(i), i.foundAt)

  private fun message(i: ScamFeedItem) = when (i.status) {
    "LIVE" -> "Đã lên Lướt tin. Cảm ơn bạn đã chia sẻ!"
    "HIDDEN" -> "Đội ngũ đã xem và chưa đăng tin này."
    "REJECTED" -> i.screenReason ?: "Tofu chưa thể đưa tin này lên."
    else -> if (i.screenVerdict == "UNSURE") "Tofu đã xem sơ bộ, cần đội ngũ xem kỹ thêm trước khi đăng." else "Tofu đã xem sơ bộ, tin đang chờ đội ngũ duyệt."
  }
}

@RestController
@RequestMapping("/api/feed/suggestions")
class FeedSuggestController(private val service: FeedSuggestService) {
  /** Suggest an article or a video for "Lướt tin" (signed in). The screening runs before the answer comes back. */
  @PostMapping
  fun suggest(@RequestBody body: SuggestRequest): SuggestionView = service.suggest(currentUserId(), body)

  /** The signed-in user's own suggestions and where each one stands. */
  @GetMapping("/mine")
  fun mine(): List<SuggestionView> = service.mine(currentUserId())
}

