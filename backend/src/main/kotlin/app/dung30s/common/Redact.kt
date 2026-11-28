package app.dung30s.common

/** Masks phone and account numbers before anything is logged. */
object Redact {
  private val longDigits = Regex("""\+?\d[\d .-]{6,}\d""")

  fun text(s: String): String = longDigits.replace(s) { m ->
    val digits = m.value.filter(Char::isDigit)
    if (digits.length < 8) m.value else "•••" + digits.takeLast(3)
  }
}
