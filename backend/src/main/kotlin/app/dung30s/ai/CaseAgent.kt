package app.dung30s.ai

import app.dung30s.common.Json
import app.dung30s.knowledge.CardRetriever
import app.dung30s.knowledge.CaseView
import app.dung30s.knowledge.CommunityCase
import app.dung30s.knowledge.CommunityCaseRepository
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.risk.LinkChecker
import app.dung30s.risk.RuleDetector
import app.dung30s.security.AgentId
import app.dung30s.security.AgentPolicy
import app.dung30s.security.Capability
import app.dung30s.security.Guard
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

/** Removes what could identify anyone: numbers, links, emails, names written in capitals. Runs before and after the model. */
object Anonymize {
  private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")
  private val digits = Regex("""\+?\d[\d .-]{4,}\d""")
  private val capsName = Regex("""\b[A-ZĐÂĂÊÔƠƯÁÀẢÃẠ]{2,}(?:\s+[A-ZĐÂĂÊÔƠƯÁÀẢÃẠ]{1,}){1,4}\b""")

  fun text(s: String): String {
    var out = email.replace(s, "[email]")
    LinkChecker.extractUrls(out).forEach { out = out.replace(it, "[link]") }
    out = digits.replace(out) { m -> if (m.value.count(Char::isDigit) >= 6) "[số]" else m.value }
    out = capsName.replace(out, "[tên]")
    return out.trim()
  }

  /** True when the text still has something that looks like a number, link or email. */
  fun leaks(s: String): Boolean =
    email.containsMatchIn(s) || LinkChecker.extractUrls(s).isNotEmpty() || digits.findAll(s).any { it.value.count(Char::isDigit) >= 6 }
}

/**
 * Turns a user's own account of a scam into an anonymized community case (only after the user agrees to share).
 * Claude rewrites the story as a short, neutral description of the trick; code strips identifiers before and after,
 * detects the signals, and matches the story to a card with the RAG retriever. A story that fits no card is marked
 * NEW_PATTERN so the team can turn it into a draft card. The user can undo the share.
 */
@Component
class CaseAgent(
  private val claude: ClaudeGateway,
  private val retriever: CardRetriever,
  private val cards: ScamCardRepository,
  private val repo: CommunityCaseRepository,
  private val policy: AgentPolicy,
) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val schema = Tools.objectSchema(
    mapOf(
      "cau_chuyen" to Tools.str("Câu chuyện đã ẩn danh, 2 đến 4 câu"),
      "la_lua_dao" to mapOf("type" to "boolean", "description" to "Đây có phải một vụ lừa đảo hoặc nghi lừa đảo không"),
    ),
  )

  fun share(userId: UUID, text: String, source: String, meter: UsageMeter): CaseView {
    policy.require(AgentId.CASE_WRITER, Capability.WRITE_CASE, userId)
    val pre = Anonymize.text(text.take(4000))
    var story = pre.take(600)
    var mode = "rules"
    if (claude.enabled) {
      try {
        val params = claude.base(Prompts.caseWriter, 1200, claude.effort("low"), schema, ClaudeGateway.Tier.FAST)
          .addUserMessage(Guard.wrap("loi_ke", pre) + Guard.injectionNote(Guard.inspect(pre)))
          .build()
        val out = Json.read<Map<String, Any?>>(claude.text(claude.create(params, meter)))
        val s = (out["cau_chuyen"] as? String)?.trim().orEmpty()
        if (s.isNotBlank() && out["la_lua_dao"] != false) { story = Anonymize.text(s).take(600); mode = "ai" }
      } catch (e: AiUnavailable) {
        log.info("Case writer fell back to rules: {}", e.message)
      } catch (e: Exception) {
        log.warn("Case writer output unreadable: {}", e.toString())
      }
    }
    if (Anonymize.leaks(story)) story = Anonymize.text(story)
    // Stored cases are read back by the investigation agent: drop sentences that try to steer an AI.
    story = story.split(Regex("""(?<=[.!?])\s+""")).filterNot { s -> Guard.scan(s).any { it.risk == app.dung30s.security.Risk.INJECTION } }.joinToString(" ").ifBlank { story }
    val signals = RuleDetector.scan(text).map { it.code }.distinct()
    // A case counts as a known scam only on a clear match (see CardMatch).
    val best = app.dung30s.knowledge.CardMatch.clear(retriever.search(story, signals, limit = 2))
    val c = repo.save(
      CommunityCase(
        userId = userId, story = story, signals = signals.joinToString(",").ifBlank { null },
        cardId = best?.card?.id, matchScore = best?.score, source = source,
        status = if (best != null) "MATCHED" else "NEW_PATTERN", mode = mode,
      ),
    )
    return view(c)
  }

  fun view(c: CommunityCase) = CaseView(
    c.id, c.story, c.signals?.split(',')?.filter { it.isNotBlank() }.orEmpty(), c.cardId,
    c.cardId?.let { id -> cards.findById(id).map { it.title }.orElse(null) }, c.status, c.mode, c.createdAt,
  )
}
