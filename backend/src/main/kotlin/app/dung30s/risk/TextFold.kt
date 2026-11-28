package app.dung30s.risk

import java.text.Normalizer

/**
 * Vietnamese text without tone marks, lowercased, one output char per input char.
 * Scam messages are often typed without diacritics ("chuyen tien gap"), so every rule and every quote
 * check works on the folded form. Same length means a match position maps straight back to the original.
 */
object TextFold {
  fun fold(s: String): String {
    val out = StringBuilder(s.length)
    for (c in s) out.append(foldChar(c))
    return out.toString()
  }

  fun foldChar(c: Char): Char {
    if (c == 'đ' || c == 'Đ') return 'd'
    val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: c
    return base.lowercaseChar()
  }

  /** Folded, with runs of whitespace and punctuation collapsed: for comparing a quote with the text. */
  fun loose(s: String): String = fold(s).replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

  /** Syllable tokens for retrieval. */
  fun tokens(s: String): List<String> = loose(s).split(' ').filter { it.length > 1 || it.firstOrNull()?.isDigit() == true }
}
