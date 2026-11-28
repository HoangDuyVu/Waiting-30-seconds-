package app.dung30s.risk

/** One matched signal, with the exact words that prove it. */
data class Evidence(
  val code: String,
  val quote: String,
  /** "message" = quoted from the pasted text or screenshot, "answer" = the user's answer to a probe question, "rule" = rule detector only. */
  val source: String = "message",
  val note: String? = null,
)

object QuoteVerifier {
  /**
   * True when every fragment of [quote] (split on "…" or "...") appears in [text], ignoring tone marks,
   * case, spacing and punctuation. This is what stops a model from inventing evidence.
   */
  fun appearsIn(quote: String, text: String): Boolean {
    val hay = " " + TextFold.loose(text) + " "
    val parts = quote.split("…", "...").map { TextFold.loose(it) }.filter { it.isNotBlank() }
    if (parts.isEmpty()) return false
    val total = parts.sumOf { it.length }
    if (total < 4) return false
    return parts.all { hay.contains(it) }
  }
}
