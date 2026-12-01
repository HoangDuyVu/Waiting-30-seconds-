package app.dung30s.common

/** Masks phone and account numbers before anything is logged. */
object Redact {
  private val longDigits = Regex("""\+?\d[\d .-]{6,}\d""")

  fun text(s: String): String = longDigits.replace(s) { m ->
    val digits = m.value.filter(Char::isDigit)
    if (digits.length < 8) m.value else "•••" + digits.takeLast(3)
  }

  private val money = Regex("""\d{1,3}([.,]\d{3})+""")

  /** A currency word right after the number, as a whole word ("tr" but not "trong"). */
  private val currency = Regex("""^\s*(vnđ|vnd|đồng|đ|nghìn|ngàn|triệu|tỷ|tr|k|d)(?!\p{L})""", RegexOption.IGNORE_CASE)

  /** Like [text], but keeps money amounts ("15.000.000đ") readable: only account and phone numbers are masked. */
  fun keepMoney(s: String): String = longDigits.replace(s) { m ->
    val digits = m.value.filter(Char::isDigit)
    val isMoney = money.matches(m.value) && currency.containsMatchIn(s.substring(m.range.last + 1))
    if (digits.length < 8 || isMoney) m.value else "•••" + digits.takeLast(3)
  }
}
