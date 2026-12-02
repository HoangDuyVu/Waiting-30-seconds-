package app.dung30s.risk

import app.dung30s.knowledge.ReportExtractor

/**
 * Something sent to "Kiểm tra" that is not a message to check: a greeting, a random photo, keyboard mash.
 * Tofu answers with [reply] (did you send the wrong thing?) instead of investigating and asking questions.
 * [kind]: "greeting", "not_a_message" (a photo that is no chat, call or payment screen), "spam", "off_topic".
 */
data class OffTopic(val kind: String, val reply: String)

object OffTopicRules {
  val KINDS = listOf("greeting", "not_a_message", "spam", "off_topic")

  private val greetings = setOf(
    "hi", "hello", "helo", "hey", "alo", "a lo", "chao", "xin chao", "chao ban", "chao tofu", "hi tofu", "hello tofu",
    "tofu", "tofu oi", "oi", "e", "ê", "test", "thu", "ok", "oke", "okay", "hu", "yo", "hii", "hiii", "cam on", "thanks", "thank you",
  )

  fun reply(kind: String): String = when (kind) {
    "greeting" -> "Chào bạn! Dán tin nhắn lạ hoặc gửi ảnh chụp đoạn chat, Tofu xem giúp nhé."
    "not_a_message" -> "Ảnh này không giống tin nhắn hay màn hình chuyển tiền. Bạn có gửi nhầm không? Gửi ảnh chụp đoạn chat hoặc tin nhắn lạ nhé."
    "spam" -> "Tofu chưa hiểu nội dung này. Dán tin nhắn bạn muốn kiểm tra nhé."
    else -> "Tofu chỉ giúp kiểm tra tin nhắn, cuộc gọi hay yêu cầu chuyển tiền đáng ngờ. Bạn có gửi nhầm không?"
  }

  /**
   * Checked by code before any AI call (no quota used), for text only: a photo needs the model to look at it.
   * Conservative: anything with a number, a link or a scam signal is always checked.
   */
  fun precheck(text: String, hasImages: Boolean): OffTopic? {
    if (hasImages || mustCheck(text)) return null
    val loose = TextFold.loose(text).lowercase()
    val letters = loose.count { it.isLetter() }
    val kind = when {
      loose in greetings -> "greeting"
      letters < 2 -> "spam"
      // One character repeated ("aaaaaaa", "hahahaha" is fine) or no vowel in a long run of letters.
      loose.length >= 5 && loose.filter { it != ' ' }.toSet().size <= 1 -> "spam"
      letters >= 8 && !loose.contains(' ') && loose.none { it in "aeiouy" } -> "spam"
      else -> null
    }
    return kind?.let { OffTopic(it, reply(it)) }
  }

  /** A message that may hide a scam is never sent away as off topic, whatever the model said. */
  fun mustCheck(text: String): Boolean =
    text.isNotBlank() && (RuleDetector.scan(text).isNotEmpty() || ReportExtractor.extract(text).isNotEmpty() || LinkChecker.extractUrls(text).isNotEmpty())
}

/**
 * "check số 0347 222 533 có lừa đảo không?", or a bare number: a question about a phone number or account, not a
 * message from someone. Answered at once from the community reports, without probe questions or the AI.
 * Links are left to the full check (it looks at the domain too); anything with a scam signal is a message to check.
 */
object LookupQuestion {
  private val asking = Regex("""\b(check|chek|ck|kiem tra|ktra|tra|tra cuu|tra giup|xem|xem giup|lua|lua dao|scam|uy tin|an toan|co phai|dang tin|tin duoc|bao cao|cua ai|la ai|so nay|stk nay|tai khoan nay|co sao|co van de|nguy hiem)\b""")

  fun detect(text: String): List<app.dung30s.knowledge.Found>? {
    val found = ReportExtractor.extract(text)
    if (found.isEmpty() || found.size > 3 || found.any { it.kind == "LINK" } || LinkChecker.extractUrls(text).isNotEmpty()) return null
    val rest = found.fold(text) { t, f -> t.replace(f.value, " ") }
    if (RuleDetector.scan(rest).isNotEmpty()) return null
    val words = TextFold.loose(rest).lowercase().split(' ').filter { it.isNotBlank() }
    val bare = words.size <= 3
    return found.takeIf { words.size <= 14 && (bare || asking.containsMatchIn(words.joinToString(" "))) }
  }
}
