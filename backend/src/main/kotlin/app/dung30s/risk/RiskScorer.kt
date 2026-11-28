package app.dung30s.risk

/** 3 = Rất nguy hiểm, 2 = Đáng ngờ, 1 = Chưa thấy dấu hiệu rõ. There is no "safe" level. */
data class RiskResult(val level: Int, val points: Int, val decisive: List<String>, val codes: List<String>) {
  val label: String get() = LEVEL_LABELS.getValue(level)
}

val LEVEL_LABELS = mapOf(3 to "Rất nguy hiểm", 2 to "Đáng ngờ", 1 to "Chưa thấy dấu hiệu rõ")

/**
 * The score is computed here, in code, never by the model (plan 5B):
 * any group-A signal -> level 3; otherwise B=3 and C=1 points, >= 6 -> 3, 3..5 -> 2, < 3 -> 1.
 * The same evidence always gives the same result.
 */
object RiskScorer {
  fun score(evidence: Collection<Evidence>): RiskResult {
    val codes = evidence.map { it.code.uppercase() }.distinct().sorted()
    val signals = codes.mapNotNull(Signals::get)
    val decisive = signals.filter { it.group == Group.A }.map { it.code }
    val points = signals.filter { it.group != Group.A }.sumOf { it.group.points }
    val level = when {
      decisive.isNotEmpty() || points >= 6 -> 3
      points >= 3 -> 2
      else -> 1
    }
    return RiskResult(level, points, decisive, codes)
  }
}
