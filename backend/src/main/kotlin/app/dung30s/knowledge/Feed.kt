package app.dung30s.knowledge

import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.common.Json
import app.dung30s.common.NotFound
import app.dung30s.config.AppProperties
import app.dung30s.security.AuditService
import app.dung30s.security.Permission
import app.dung30s.security.Rbac
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** One entry of "Lướt tin": a link to an article, a video or a reel (short vertical video) about a scam. */
@Entity
@Table(name = "scam_feed_items")
class ScamFeedItem(
  @Id val id: UUID = UUID.randomUUID(),
  /** ARTICLE, VIDEO or REEL. */
  var kind: String,
  var title: String,
  /** One sentence: how the trick works. */
  var hook: String?,
  val url: String,
  var host: String,
  @Column(name = "source_name") var sourceName: String,
  var thumbnail: String?,
  @Column(name = "embed_url") var embedUrl: String?,
  @Column(name = "published_on") var publishedOn: LocalDate?,
  /** The scam card this item illustrates; shown only while that card is published. */
  @Column(name = "card_id") var cardId: String?,
  /** LIVE, PENDING (waits for a person) or HIDDEN. */
  var status: String,
  @Column(name = "found_by") val foundBy: String,
  @Column(name = "found_at") val foundAt: Instant = Instant.now(),
  /** Set when a user suggested it (foundBy = "user"); the account, kept for "Đề xuất của bạn" and the daily cap. */
  @Column(name = "suggested_by") var suggestedBy: UUID? = null,
  @Column(name = "suggest_note") var suggestNote: String? = null,
  /** The screening agent's verdict on a suggestion: OK, UNSURE or REJECT. */
  @Column(name = "screen_verdict") var screenVerdict: String? = null,
  @Column(name = "screen_reason") var screenReason: String? = null,
  /** "ai" or "rules". */
  @Column(name = "screen_by") var screenBy: String? = null,
)

interface ScamFeedItemRepository : JpaRepository<ScamFeedItem, UUID> {
  fun findByUrl(url: String): ScamFeedItem?
  fun findByStatusOrderByFoundAtDesc(status: String): List<ScamFeedItem>
  fun countByFoundBy(foundBy: String): Long
  fun findFirstByEmbedUrl(embedUrl: String): ScamFeedItem?
  fun findAllBySuggestedBy(suggestedBy: UUID): List<ScamFeedItem>
  fun findTop30BySuggestedByOrderByFoundAtDesc(suggestedBy: UUID): List<ScamFeedItem>
  fun countBySuggestedByAndFoundAtAfter(suggestedBy: UUID, after: Instant): Long
  fun findTop40ByStatusOrderByFoundAtDesc(status: String): List<ScamFeedItem>
}

/** What the team sees about a user's suggestion: their note and the screening agent's verdict. */
data class FeedReview(val note: String?, val verdict: String?, val reason: String?, val by: String?)

data class FeedCardRef(val id: String, val title: String, val group: String, val icon: String)

data class FeedItemView(
  val id: UUID,
  val kind: String,
  val title: String,
  val hook: String?,
  val url: String,
  val host: String,
  val sourceName: String,
  val thumbnail: String?,
  val embedUrl: String?,
  val publishedOn: LocalDate?,
  val foundAt: Instant,
  val status: String,
  val card: FeedCardRef?,
  /** Found by the agent today (not a seeded source). */
  val fresh: Boolean = false,
  /** Who brought it in: seed, research, admin or user. */
  val foundBy: String = "",
  /** Team views only: the suggester's note and the screening, for an item a user suggested. */
  val review: FeedReview? = null,
)

data class FeedPage(val items: List<FeedItemView>, val newToday: Int, val total: Int)

/** What an agent (or a team member) found: a link plus what it already knows about it. */
data class FeedCandidate(
  val url: String,
  val title: String,
  val hook: String? = null,
  val publishedOn: LocalDate? = null,
  val cardId: String? = null,
  val sourceName: String? = null,
)

/** One link the team picked for "Lướt tin" (resources/data/feed.json); the hook is our own one-line summary. */
data class CuratedLink(
  val url: String = "",
  val title: String = "",
  val hook: String? = null,
  val source: String? = null,
  val image: String? = null,
  val date: String? = null,
  val cardId: String? = null,
)

data class CuratedFeed(val items: List<CuratedLink> = emptyList())

/** Recognises video links and turns them into embeddable players and thumbnails, without fetching anything. */
object FeedLinks {
  data class Video(val kind: String, val platform: String, val id: String, val embedUrl: String, val thumbnail: String?)

  private val ytWatch = Regex("""^(?:https?://)?(?:www\.|m\.)?youtube\.com/watch\?(?:.*&)?v=([A-Za-z0-9_-]{11})""")
  private val ytShort = Regex("""^(?:https?://)?(?:www\.|m\.)?youtube\.com/shorts/([A-Za-z0-9_-]{11})""")
  private val ytBe = Regex("""^(?:https?://)?youtu\.be/([A-Za-z0-9_-]{11})""")
  private val tiktok = Regex("""^(?:https?://)?(?:www\.|m\.)?tiktok\.com/@[^/]+/video/(\d{8,25})""")

  fun video(url: String): Video? {
    val u = url.trim()
    ytShort.find(u)?.let { val id = it.groupValues[1]; return yt("REEL", id) }
    (ytWatch.find(u) ?: ytBe.find(u))?.let { val id = it.groupValues[1]; return yt("VIDEO", id) }
    tiktok.find(u)?.let { val id = it.groupValues[1]; return Video("REEL", "tiktok", id, "https://www.tiktok.com/player/v1/$id?music_info=0&description=0&rel=0", null) }
    return null
  }

  // youtube-nocookie: the player sets no tracking cookies until the viewer presses play.
  private fun yt(kind: String, id: String) =
    Video(kind, "youtube", id, "https://www.youtube-nocookie.com/embed/$id?playsinline=1&rel=0&modestbranding=1", "https://i.ytimg.com/vi/$id/hqdefault.jpg")

  fun host(url: String): String? = runCatching { URI(url.trim()).host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()

  fun hostAllowed(host: String, list: List<String>) = list.any { val h = it.lowercase(); host == h || host.endsWith(".$h") }

  /** Readable names for the allow-listed sites. */
  val names = mapOf(
    "bocongan.gov.vn" to "Bộ Công an",
    "congan.com.vn" to "Báo Công an TP.HCM",
    "sbv.gov.vn" to "Ngân hàng Nhà nước",
    "vnba.org.vn" to "Hiệp hội Ngân hàng",
    "chinhphu.vn" to "Cổng TTĐT Chính phủ",
    "tienphong.vn" to "Báo Tiền Phong",
    "lsvn.vn" to "Báo Luật sư Việt Nam",
    "htv.vn" to "HTV",
    "cafef.vn" to "CafeF",
    "baochinhphu.vn" to "Báo Chính phủ",
    "ncsc.gov.vn" to "Trung tâm Giám sát an toàn không gian mạng",
    "vnexpress.net" to "VnExpress",
    "tuoitre.vn" to "Tuổi Trẻ",
    "thanhnien.vn" to "Thanh Niên",
    "dantri.com.vn" to "Dân trí",
    "vietnamnet.vn" to "VietNamNet",
    "nld.com.vn" to "Người Lao Động",
    "vtv.vn" to "VTV",
    "nhandan.vn" to "Nhân Dân",
    "youtube.com" to "YouTube",
    "youtu.be" to "YouTube",
    "tiktok.com" to "TikTok",
  )

  fun nameOf(host: String) = names.entries.firstOrNull { host == it.key || host.endsWith(".${it.key}") }?.value ?: host
}

/**
 * The store behind "Lướt tin". Articles from the allow-listed official and press sites go live at once (they are
 * links to warnings those sites published). Videos and reels can come from any channel, so a person approves each one.
 */
@Service
class FeedService(
  private val repo: ScamFeedItemRepository,
  private val cards: ScamCardRepository,
  private val props: AppProperties,
) {
  private val log = LoggerFactory.getLogger(javaClass)
  private val vn = ZoneId.of("Asia/Ho_Chi_Minh")
  private companion object { val CURATED_ON: LocalDate = LocalDate.of(2026, 11, 30) }

  private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).followRedirects(HttpClient.Redirect.NEVER).build()

  /** Adds a link if it is new and allowed; returns the saved item, or null when skipped. Never throws on a bad link. */
  fun add(c: FeedCandidate, foundBy: String, liveVideos: Boolean = false): ScamFeedItem? {
    val url = c.url.trim().take(1000)
    if (!url.startsWith("https://") && !url.startsWith("http://")) return null
    if (repo.findByUrl(url) != null) return null
    val host = FeedLinks.host(url) ?: return null
    val video = FeedLinks.video(url)
    val item = if (video != null) {
      if (!FeedLinks.hostAllowed(host, props.research.videoHosts)) return null
      val meta = oembed(video.platform, url)
      ScamFeedItem(
        kind = video.kind, title = (c.title.ifBlank { meta["title"] ?: "" }).ifBlank { "Video cảnh báo lừa đảo" }.take(300), hook = c.hook?.take(400),
        url = url, host = host, sourceName = (meta["author_name"] ?: c.sourceName ?: FeedLinks.nameOf(host)).take(200),
        thumbnail = video.thumbnail ?: meta["thumbnail_url"], embedUrl = video.embedUrl, publishedOn = c.publishedOn,
        cardId = c.cardId, status = if (liveVideos) "LIVE" else "PENDING", foundBy = foundBy,
      )
    } else {
      if (!FeedLinks.hostAllowed(host, props.curator.allowedHosts)) return null
      ScamFeedItem(
        kind = "ARTICLE", title = c.title.ifBlank { url }.take(300), hook = c.hook?.take(400),
        url = url, host = host, sourceName = (c.sourceName ?: FeedLinks.nameOf(host)).take(200),
        thumbnail = ogImage(url, host), embedUrl = null, publishedOn = c.publishedOn,
        cardId = c.cardId ?: cardForUrl(url), status = "LIVE", foundBy = foundBy,
      )
    }
    return runCatching { repo.save(item) }.onFailure { log.debug("Feed save skipped {}: {}", url, it.toString()) }.getOrNull()
  }

  /** The feed, newest first: today's finds, then the rest by the date the source published them. */
  fun page(offset: Int, limit: Int): FeedPage {
    // "Lướt tin" is for watching: videos and reels only. Articles stay in the store (they back the scam cards).
    val live = repo.findByStatusOrderByFoundAtDesc("LIVE").filter { it.kind != "ARTICLE" }
    val today = LocalDate.now(vn).atStartOfDay(vn).toInstant()
    val sorted = live.sortedWith(
      compareByDescending<ScamFeedItem> { it.foundAt >= today && it.foundBy != "seed" }
        .thenByDescending { it.publishedOn ?: LocalDate.ofInstant(it.foundAt, vn) }
        .thenByDescending { it.foundAt },
    )
    val slice = sorted.drop(offset.coerceAtLeast(0)).take(limit.coerceIn(1, 30))
    val newToday = live.count { it.foundAt >= today && it.foundBy != "seed" }
    return FeedPage(views(slice), newToday, sorted.size)
  }

  fun pending(): List<FeedItemView> = views(repo.findByStatusOrderByFoundAtDesc("PENDING"), forTeam = true)

  /** Suggestions the screening agent filtered out, newest first, so the team can overrule it. */
  fun rejected(): List<FeedItemView> = views(repo.findTop40ByStatusOrderByFoundAtDesc("REJECTED"), forTeam = true)

  fun setStatus(id: UUID, status: String): FeedItemView {
    val item = repo.findById(id).orElseThrow { NotFound() }
    item.status = status
    return views(listOf(repo.save(item)), forTeam = true).first()
  }

  /** Titles already in the feed, so the research agent does not bring the same story back. */
  fun recentTitles(n: Int): List<String> = repo.findAll().sortedByDescending { it.foundAt }.take(n).map { it.title }

  /**
   * The team's picked articles and videos (resources/data/feed.json), checked by hand to exist. Added on every start
   * when new (a link already in the feed is left alone, so a hidden one stays hidden). Nothing is fetched: titles,
   * sources and images come from the file, videos get their player and thumbnail from the link itself.
   */
  fun seedCurated() {
    val list = runCatching {
      org.springframework.core.io.ClassPathResource("data/feed.json").inputStream.use { Json.mapper.readValue(it, CuratedFeed::class.java) }.items
    }.getOrElse { log.warn("Curated feed unreadable: {}", it.toString()); return }
    val published = cards.findByStatus("PUBLISHED").map { it.id }.toSet()
    var n = 0
    var undated = 0
    for (c in list) {
      val url = c.url.trim()
      if (!url.startsWith("https://") || c.title.isBlank() || repo.findByUrl(url) != null) continue
      val host = FeedLinks.host(url) ?: continue
      val video = FeedLinks.video(url)
      if (video == null && !FeedLinks.hostAllowed(host, props.curator.allowedHosts)) continue
      if (video != null && !FeedLinks.hostAllowed(host, props.research.videoHosts)) continue
      val day = c.date?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
      repo.save(
        ScamFeedItem(
          kind = video?.kind ?: "ARTICLE", title = c.title.take(300), hook = c.hook?.take(400), url = url, host = host,
          sourceName = (c.source ?: FeedLinks.nameOf(host)).take(200),
          thumbnail = video?.thumbnail ?: c.image?.takeIf { it.startsWith("https://") }?.take(1000), embedUrl = video?.embedUrl,
          publishedOn = day, cardId = c.cardId?.takeIf { it in published }, status = "LIVE", foundBy = "team",
          // Never "new today". Items without a known date are spread a few days apart (the date is internal, only
          // for ordering), so videos, reels and articles alternate instead of coming in one block.
          foundAt = (day ?: CURATED_ON.minusDays(5L * undated++)).atTime(12, 0).atZone(vn).toInstant(),
        ),
      )
      n++
    }
    if (n > 0) log.info("Scam feed: {} curated items added", n)
  }

  /** First start: every official source the team's cards were checked against becomes an article in the feed. */
  fun seedFromCards() {
    if (repo.countByFoundBy("seed") > 0) return
    var n = 0
    for (card in cards.findByStatus("PUBLISHED")) {
      for (s in card.sources) {
        val host = FeedLinks.host(s.url) ?: continue
        if (repo.findByUrl(s.url) != null) continue
        repo.save(
          ScamFeedItem(
            kind = if (FeedLinks.video(s.url) != null) FeedLinks.video(s.url)!!.kind else "ARTICLE",
            title = s.title.take(300), hook = card.summary.take(400), url = s.url, host = host, sourceName = s.org.take(200),
            thumbnail = FeedLinks.video(s.url)?.thumbnail, embedUrl = FeedLinks.video(s.url)?.embedUrl,
            publishedOn = s.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: card.warnedAt,
            cardId = card.id, status = "LIVE", foundBy = "seed", foundAt = card.createdAt,
          ),
        )
        n++
      }
    }
    log.info("Scam feed: {} items seeded from card sources", n)
  }

  fun views(items: List<ScamFeedItem>, forTeam: Boolean = false): List<FeedItemView> {
    val ids = items.mapNotNull { it.cardId }.toSet()
    val today = LocalDate.now(vn).atStartOfDay(vn).toInstant()
    val published = if (ids.isEmpty()) emptyMap() else cards.findAllById(ids).filter { it.status == "PUBLISHED" }.associateBy { it.id }
    return items.map { i ->
      FeedItemView(
        i.id, i.kind, i.title, i.hook, i.url, i.host, i.sourceName, i.thumbnail, i.embedUrl, i.publishedOn, i.foundAt, i.status,
        i.cardId?.let { published[it] }?.let { FeedCardRef(it.id, it.title, it.group, it.icon) },
        fresh = i.foundAt >= today && i.foundBy != "seed",
        foundBy = i.foundBy,
        review = if (forTeam && i.foundBy == "user") FeedReview(i.suggestNote, i.screenVerdict, i.screenReason, i.screenBy) else null,
      )
    }
  }

  fun cardForUrl(url: String): String? {
    val key = url.lowercase().trimEnd('/')
    return cards.findByStatus("PUBLISHED").firstOrNull { c -> c.sources.any { it.url.lowercase().trimEnd('/') == key } }?.id
  }

  /** Title, channel and thumbnail of a video from the platform's public oEmbed endpoint (fixed hosts only). */
  fun oembed(platform: String, url: String): Map<String, String> {
    val endpoint = when (platform) {
      "youtube" -> "https://www.youtube.com/oembed?format=json&url="
      "tiktok" -> "https://www.tiktok.com/oembed?url="
      else -> return emptyMap()
    }
    return runCatching {
      val body = get(endpoint + URLEncoder.encode(url, Charsets.UTF_8)) ?: return emptyMap()
      Json.read<Map<String, Any?>>(body).filterValues { it is String }.mapValues { it.value as String }
    }.getOrDefault(emptyMap())
  }

  /** The article's preview image (og:image), read from an allow-listed page. */
  fun ogImage(url: String, host: String): String? = articleMeta(url, host)["image"]

  /**
   * og:title and og:image of a page on an allow-listed site. Pages on any other host are never fetched (a user's link
   * could point anywhere, including inside our own network), so they come back empty.
   */
  fun articleMeta(url: String, host: String): Map<String, String> {
    if (!FeedLinks.hostAllowed(host, props.curator.allowedHosts)) return emptyMap()
    val html = runCatching { get(url) }.getOrNull() ?: return emptyMap()
    fun og(name: String) = (
      Regex("""<meta[^>]+property=["']og:$name["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
        ?: Regex("""<meta[^>]+content=["']([^"']+)["'][^>]*property=["']og:$name["']""", RegexOption.IGNORE_CASE).find(html)
      )?.groupValues?.get(1)?.replace("&amp;", "&")?.trim()
    return buildMap {
      og("image")?.takeIf { it.startsWith("https://") }?.let { put("image", it.take(1000)) }
      og("title")?.takeIf { it.isNotBlank() }?.let { put("title", it.take(300)) }
    }
  }

  private fun get(url: String): String? {
    val req = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(8)).header("User-Agent", "Mozilla/5.0 (compatible; Dung30sBot/1.0)").GET().build()
    val res = http.send(req, HttpResponse.BodyHandlers.ofInputStream())
    if (res.statusCode() != 200) { res.body().close(); return null }
    return res.body().use { String(it.readNBytes(400_000), Charsets.UTF_8) }
  }
}

@RestController
@RequestMapping("/api/feed")
class FeedController(private val feed: FeedService) {
  /** "Lướt tin": newest first, in pages. Public, like the scam cards. */
  @GetMapping
  fun list(@RequestParam(defaultValue = "0") offset: Int, @RequestParam(defaultValue = "10") limit: Int): FeedPage = feed.page(offset, limit)
}

data class FeedAddRequest(val url: String, val title: String? = null, val hook: String? = null, val cardId: String? = null)

/** Team-only: approve or hide videos the research agent found, or add a link by hand. */
@RestController
@RequestMapping("/api/admin/feed")
class AdminFeedController(private val feed: FeedService, private val audit: AuditService) {
  @GetMapping("/pending")
  fun pending(): List<FeedItemView> {
    Rbac.require(Permission.REVIEW_DRAFTS)
    return feed.pending()
  }

  @GetMapping("/rejected")
  fun rejected(): List<FeedItemView> {
    Rbac.require(Permission.REVIEW_DRAFTS)
    return feed.rejected()
  }

  @PostMapping
  fun add(@RequestBody body: FeedAddRequest): FeedItemView {
    Rbac.require(Permission.PUBLISH_CARD)
    val item = feed.add(FeedCandidate(body.url, body.title.orEmpty(), body.hook, cardId = body.cardId), "admin", liveVideos = true)
      ?: throw BadInput("Link đã có, hoặc không thuộc các trang được phép (trang chính thức, báo chí, YouTube, TikTok)")
    audit.record(currentUserId(), "admin", "feed-add:${item.id}", true)
    return feed.setStatus(item.id, item.status)
  }

  @PostMapping("/{id}/approve")
  fun approve(@PathVariable id: UUID): FeedItemView {
    Rbac.require(Permission.PUBLISH_CARD)
    audit.record(currentUserId(), "admin", "feed-approve:$id", true)
    return feed.setStatus(id, "LIVE")
  }

  @PostMapping("/{id}/hide")
  fun hide(@PathVariable id: UUID): FeedItemView {
    Rbac.require(Permission.PUBLISH_CARD)
    audit.record(currentUserId(), "admin", "feed-hide:$id", true)
    return feed.setStatus(id, "HIDDEN")
  }
}
