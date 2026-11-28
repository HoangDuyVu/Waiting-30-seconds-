package app.dung30s.check

import app.dung30s.knowledge.ReactionTest
import app.dung30s.knowledge.ScamCard
import app.dung30s.risk.Evidence
import app.dung30s.risk.Group
import app.dung30s.risk.RiskResult
import app.dung30s.risk.Signals

/**
 * The direct, evidence-backed conclusion shown first in a result. Built by code from the evidence, the matched card
 * and its checked sources, so it never claims more than the data supports and never says "an toàn".
 */
object Verdicts {
  fun of(risk: RiskResult, evidence: List<Evidence>, card: ScamCard?, seen: Int): String {
    val top = evidence.sortedBy { Signals.get(it.code)?.group?.ordinal ?: 9 }.firstOrNull()?.let { Signals.get(it.code)?.name?.lowercase() }
    val decisive = evidence.count { Signals.get(it.code)?.group == Group.A }
    // One short sentence. The matched scam, its official source and the community count are shown on their own line.
    return when (risk.level) {
      3 -> (if (decisive >= 2 || card != null) "Gần như chắc chắn là lừa đảo" else "Nhiều khả năng là lừa đảo") + (top?.let { ": $it." } ?: ".")
      2 -> "Đáng ngờ" + (top?.let { ": $it." } ?: ".") + " Thử phản ứng của họ trước."
      else -> "Chưa thấy dấu hiệu rõ, nhưng chưa thể nói là an toàn."
    }
  }

  /** Reaction tests: the card's own, else generic ones picked by the signals seen. */
  fun tests(card: ScamCard?, codes: Collection<String>): List<ReactionTest> {
    card?.tests?.takeIf { it.isNotEmpty() }?.let { return it.take(3) }
    return buildList {
      if (codes.any { it in setOf("B5", "A4") }) add(ReactionTest("Mình chỉ chuyển vào tài khoản đứng đúng tên tổ chức hoặc tên bạn thôi nhé.", "Đưa tài khoản cá nhân, tên người khác"))
      if (codes.any { it in setOf("B2", "B6") }) add(ReactionTest("Mình gặp trực tiếp hoặc gọi điện thoại thường rồi nói tiếp nhé.", "Né gặp, né gọi, chỉ nhắn tin"))
      add(ReactionTest("Mình sẽ kiểm tra qua kênh chính thức rồi trả lời sau.", "Giục làm ngay, dọa hết hạn, bị phạt"))
      add(ReactionTest("Bạn cho mình tên đầy đủ và nơi làm việc để mình kiểm tra.", "Lảng tránh, đổi chủ đề, tỏ ra khó chịu"))
    }.take(3)
  }

  fun testNote(risk: RiskResult): String =
    if (risk.level == 3 && risk.decisive.isNotEmpty()) "Đã rõ, dừng liên lạc là đủ. Muốn chắc thì gửi thử một câu."
    else "Gửi thử một câu, rồi dán câu trả lời của họ vào đây."
}
