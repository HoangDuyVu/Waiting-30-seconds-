package app.dung30s.knowledge

import app.dung30s.risk.TextFold
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ln

data class Retrieved(val card: ScamCard, val score: Double, val why: List<String>)

/**
 * When a match is clear enough to name the scam (and cite its sources) to the user: a high score, or a fair score
 * well ahead of the runner-up. Measured on sample texts: true matches score 36-67, texts with no fitting card ~20.
 */
object CardMatch {
  fun clear(ranked: List<Retrieved>): Retrieved? {
    val top = ranked.firstOrNull() ?: return null
    val second = ranked.getOrNull(1)?.score ?: 0.0
    return top.takeIf { it.score >= 30 || (it.score >= 22 && it.score >= 1.6 * second) }
  }
}

/**
 * Retrieval over the published scam cards (the RAG side of the agents).
 *
 * BM25 over tone-mark-free syllables and syllable bigrams (Vietnamese words are mostly two syllables,
 * so bigrams carry most of the meaning), plus two boosts from data we already hold:
 *  - signal overlap: cards whose signals match the evidence found so far,
 *  - user profile: cards that target the user's role and interests (from the 5 onboarding answers).
 * No embedding service is needed, so it works offline and costs nothing; the corpus is small and curated.
 */
@Component
class CardRetriever(private val repo: ScamCardRepository) {
  private class Doc(val card: ScamCard, val tf: Map<String, Int>, val len: Int)

  private class Index(val docs: List<Doc>, val df: Map<String, Int>, val avgLen: Double)

  private val index = AtomicReference(Index(emptyList(), emptyMap(), 1.0))

  fun rebuild() {
    val docs = repo.findByStatus("PUBLISHED").map { card ->
      val text = buildString {
        repeat(2) { append(card.title).append(' ') }
        append(card.summary).append(' ')
        card.steps.forEach { append(it).append(' ') }
        card.phrases.forEach { append(it).append(' ') }
        append(card.group)
      }
      val terms = terms(text)
      Doc(card, terms.groupingBy { it }.eachCount(), terms.size)
    }
    val df = HashMap<String, Int>()
    docs.forEach { d -> d.tf.keys.forEach { df.merge(it, 1, Int::plus) } }
    index.set(Index(docs, df, docs.map { it.len }.average().takeIf { !it.isNaN() } ?: 1.0))
  }

  fun search(query: String, signals: Collection<String> = emptyList(), profileTags: Collection<String> = emptyList(), limit: Int = 3): List<Retrieved> {
    val idx = index.get()
    if (idx.docs.isEmpty()) return emptyList()
    val q = terms(query).distinct()
    val n = idx.docs.size.toDouble()
    val k1 = 1.4
    val b = 0.75
    val scored = idx.docs.map { d ->
      var s = 0.0
      for (t in q) {
        val f = d.tf[t] ?: continue
        val idf = ln(1 + (n - (idx.df[t] ?: 0) + 0.5) / ((idx.df[t] ?: 0) + 0.5))
        s += weight(t) * idf * (f * (k1 + 1)) / (f + k1 * (1 - b + b * d.len / idx.avgLen))
      }
      val why = mutableListOf<String>()
      val overlap = d.card.signals.intersect(signals.toSet())
      if (overlap.isNotEmpty()) {
        s += 1.5 * overlap.size
        why += "Trùng dấu hiệu ${overlap.joinToString()}"
      }
      val tags = d.card.targets.intersect(profileTags.toSet())
      if (tags.isNotEmpty()) {
        s += 0.8 * tags.size
        why += "Hay nhắm vào ${tags.joinToString()}"
      }
      Retrieved(d.card, s, why)
    }
    return scored.filter { it.score > 0.5 }.sortedByDescending { it.score }.take(limit)
  }

  /** Cards for a profile with no query: who they target, then hot first. */
  fun forProfile(profileTags: Collection<String>, limit: Int): List<Retrieved> =
    index.get().docs.map { d ->
      val tags = d.card.targets.intersect(profileTags.toSet())
      Retrieved(d.card, tags.size + if (d.card.hot) 0.5 else 0.0, if (tags.isEmpty()) emptyList() else listOf("Hay nhắm vào ${tags.joinToString()}"))
    }.filter { it.score >= 1.0 }.sortedByDescending { it.score }.take(limit)

  companion object {
    /**
     * A lone syllable without tone marks is ambiguous ("ket" = kết, kẹt, két), so it counts little;
     * a syllable pair (most Vietnamese words) or a word typed with its tone marks counts fully.
     */
    fun weight(term: String): Double = when {
      term.startsWith("=") -> 1.0
      term.contains(' ') -> 1.2
      else -> 0.3
    }

    /**
     * Two views of the same words: tone-mark-free (so "chuyen tien" finds "chuyển tiền") and exact
     * lowercase with tone marks, prefixed "=", so "thử" and "thứ" are not the same word when the user typed them.
     */
    fun terms(text: String): List<String> {
      val folded = TextFold.tokens(text).filter { it !in STOP }
      val exact = text.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length > 1 && TextFold.fold(it) !in STOP && TextFold.fold(it) != it }.map { "=$it" }
      return folded + folded.zipWithNext { a, b -> "$a $b" } + exact
    }

    private val STOP = setOf("la", "va", "cua", "cho", "de", "co", "khong", "nhung", "mot", "cac", "nhu", "thi", "ma", "voi", "duoc", "nay", "do", "em", "anh", "chi", "ban", "minh", "toi", "nha", "nhe", "a", "oi", "tao", "may", "ay", "nhe", "ne", "luon", "roi", "se", "dang", "vao", "ra", "len",
      // Time words say nothing about the kind of scam.
      "thang", "ngay", "tuan", "gio", "phut", "nam", "hom", "mai", "toi", "sang", "chieu")
  }
}
