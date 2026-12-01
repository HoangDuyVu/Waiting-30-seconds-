package app.dung30s.knowledge

import app.dung30s.common.Json
import org.springframework.core.io.ClassPathResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CuratedFeedTest {
  private val items = ClassPathResource("data/feed.json").inputStream.use { Json.mapper.readValue(it, CuratedFeed::class.java) }.items
  private val articleHosts = listOf("bocongan.gov.vn", "congan.com.vn", "sbv.gov.vn", "vnba.org.vn", "chinhphu.vn", "tienphong.vn", "lsvn.vn", "htv.vn", "cafef.vn")
  private val cardIds: Set<String> = Json.read<List<Map<String, Any?>>>(ClassPathResource("data/cards.json").inputStream.use { String(it.readAllBytes()) }).mapNotNull { it["id"] as? String }.toSet()

  @Test fun `every curated link is a known video or an allow-listed article`() {
    assertTrue(items.size >= 30, "${items.size} items")
    assertEquals(items.size, items.map { it.url }.toSet().size, "no duplicate links")
    for (i in items) {
      assertTrue(i.url.startsWith("https://") && i.title.isNotBlank() && !i.hook.isNullOrBlank(), i.url)
      val video = FeedLinks.video(i.url)
      if (video == null) assertTrue(FeedLinks.hostAllowed(FeedLinks.host(i.url)!!, articleHosts), "article host not allowed: ${i.url}")
      val card: String? = i.cardId
      if (card != null) assertTrue(cardIds.contains(card), "unknown card $card")
    }
    assertTrue(items.count { FeedLinks.video(it.url)?.kind == "REEL" } >= 10, "enough reels")
  }
}
