package app.dung30s.risk

/**
 * Keyword and pattern rules for every signal that can be seen in the text.
 * They run first in every check (the agent's first tool), they are the whole check when no model is
 * configured, and they are the safety net when the model misses a decisive signal.
 * Patterns are written against [TextFold.fold] text: lowercase, no tone marks.
 */
object RuleDetector {
  private data class Rule(val code: String, val pattern: Regex, val requires: Regex? = null)

  /** `[^.!?\n]` in a rule means "same sentence"; a dot between digits (15.000.000đ) does not end it. */
  private fun r(p: String) = Regex(p.replace("""[^.!?\n]""", """(?:[^.!?\n]|(?<=\d)\.(?=\d))"""))

  private val authority = r("""\b(cong an|canh sat|vien kiem sat|toa an|co quan dieu tra|bo cong an|dieu tra vien|can bo thue|cuc thue|thanh tra)\b""")

  private val rules = listOf(
    Rule("A1", r("""(cung cap|gui|doc|nhan lai|nhap|chup|cho (minh|chi|anh|em|toi|ben)|bao)[^.!?\n]{0,30}(otp|ma xac (nhan|thuc)|mat khau|ma pin|pass)|(otp|ma xac (nhan|thuc)|mat khau)[^.!?\n]{0,25}(gui|cung cap|doc|bao)( lai)? (cho|ngay|qua)""")),
    Rule("A2", r("""(cai|tai|cai dat)( dat)? (app|ung dung|phan mem)|chia se man hinh|teamviewer|anydesk|ultraviewer|dieu khien (tu xa|may)|\.apk\b|file apk""")),
    Rule("A3", r("""(chuyen|nop|gui)[^.!?\n]{0,40}(xac minh|chung minh|kiem tra|doi chieu|phuc vu dieu tra|tam giu)|(xac minh|chung minh)[^.!?\n]{0,30}(trong sach|tai khoan|nguon tien)"""), requires = authority),
    Rule("A4", r("""tai khoan (an toan|tam giu|tam khoa|phong toa|cua co quan|cua bo cong an|chuyen dung|bao mat)""")),
    Rule("A5", r("""(phi|le phi|thue)[^.!?\n]{0,25}(giai ngan|ho so|bao hiem khoan vay|kich hoat|mo khoa|rut (tien|lai)|nhan thuong|nhan qua|hoan tien|xac minh khoan vay|giu cho|giu suat|thong quan|xet duyet)|(nop|dong|chuyen)[^.!?\n]{0,20}truoc[^.!?\n]{0,30}(nhan|rut|giai ngan|hoan)|(nop|dong) (thue|phi)[^.!?\n]{0,40}(de|moi|truoc khi) (nhan|duoc giao|giao|rut)|(de|muon) nhan (qua|thuong|xe|giai)[^.!?\n]{0,40}(nop|dong|chuyen)|(nap|chuyen|dong)( them)?[^.!?\n]{0,30}(de|moi) (mo khoa|rut|giai ngan|nhan tien)""")),
    Rule("A6", r("""(khong duoc|dung|cam|tuyet doi khong) (noi|ke|bao|cho|tiet lo)[^.!?\n]{0,30}(gia dinh|bo me|nguoi than|ban be|ai|ngan hang|vo|chong)|bi mat dieu tra|giu bi mat|(thue|ra|den) (phong )?khach san|tat (may|dien thoai)|o mot minh|khong lien lac voi""")),
    Rule("B1", r("""\b(gap|khan cap|ngay lap tuc|ngay bay gio|lam ngay|hoa toc)\b|trong (vong )?\d+ ?(phut|gio|tieng)|han chot|khoi to|bat giam|truy na|lenh bat|bi phat|khoa tai khoan|neu khong (se|thi)|trong (ngay )?hom nay|toi nay (chot|het)|sap het (suat|hang|cho)|nhieu (ban|nguoi) hoi|(giu|con) (cho em )?(them )?\d+ (phut|suat)""")),
    Rule("B3", r("""\d+ ?(k|nghin|ngan|tr|trieu|cu)[^.!?\n]{0,15}(\/ ?ngay|moi ngay|1 ngay|mot ngay|\/ ?gio)|hoa hong|loi nhuan \d+ ?%|lai (suat )?\d+ ?%[^.!?\n]{0,12}(thang|tuan|ngay)|viec nhe luong cao|thu nhap (cao|khung|hap dan)|lai \d+ ?%""")),
    // "chuyển … trước thứ 6" is a deadline, not a deposit: B4 needs a deposit/top-up word or a fee to get a job.
    Rule("B4", r("""(nap|ung)[^.!?\n]{0,25}(lam nhiem vu|nhiem vu|kich hoat|truoc)|lam nhiem vu|(chuyen|dat|tien|gui) coc|coc (truoc|giu)|dat coc 100|don hang ao|tham gia nhiem vu|(dong|nop) phi (nhan lop|nhan viec|tham gia|dang ky|giu cho|giu lop)""")),
    Rule("B6", r("""(them|ket ban|add|nhan tin qua|chuyen sang|ib|inbox|lien he qua|vao)[^.!?\n]{0,15}(zalo|telegram|tele|whatsapp|signal|viber|nhom)|nhom telegram|link nhom|t\.me\/""")),
    Rule("B7", r("""(chup|gui|cung cap|quay)[^.!?\n]{0,25}(cccd|can cuoc|cmnd|chan dung|khuon mat|xac thuc khuon mat|the ngan hang|mat truoc|mat sau|so the)""")),
    // A foreign number needs a real "+country" prefix; long account numbers start with 00 too.
    Rule("C2", r("""(?<![\d+])\+(?!84)\d{1,3}[ .-]?\d{2,4}[ .-]?\d{3,4}""")),
    Rule("C4", r("""(chuyen|nap|dong) (them|tiep)|lan cuoi|(de|moi) rut (tien|duoc)|phi rut|nang hang|bi (loi|sai) (cu phap|lenh)""")),
  )

  private val sentenceEnd = Regex("""[.!?\n]""")

  private val request = Regex("""\b(chuyen|nap|dong|nop|coc|otp|mat khau|link|cai|tai khoan|stk|ck|thanh toan|vay|muon|gui (tien|anh|ma)|bam|truy cap|tai app|ung)\b""")

  /** Whether the message asks for money, data or an action at all; if not, probe questions are pointless. */
  fun asksSomething(text: String): Boolean = request.containsMatchIn(TextFold.fold(text))

  fun scan(text: String): List<Evidence> {
    val folded = TextFold.fold(text)
    val found = LinkedHashMap<String, Evidence>()
    for (rule in rules) {
      if (rule.code in found) continue
      if (rule.requires != null && !rule.requires.containsMatchIn(folded)) continue
      val m = rule.pattern.find(folded) ?: continue
      val quote = when (rule.code) {
        // For an authority claim, quote the sentence that names the authority as well.
        "A3" -> listOfNotNull(rule.requires?.find(folded)?.let { sentenceAround(text, it.range) }, sentenceAround(text, m.range)).distinct().joinToString(" … ")
        else -> sentenceAround(text, m.range)
      }
      found[rule.code] = Evidence(rule.code, quote, source = "rule")
    }
    LinkChecker.extractUrls(text).map(LinkChecker::check).firstOrNull { it.suspicious }?.let {
      found["C1"] = Evidence("C1", it.url, source = "rule", note = it.reasons.joinToString("; "))
    }
    return found.values.toList()
  }

  /** The sentence around a match, trimmed to a readable quote. */
  private fun endsSentence(text: String, i: Int): Boolean {
    if (!sentenceEnd.matches(text[i].toString())) return false
    // 15.000.000đ: a dot between two digits is part of a number.
    return !(text[i] == '.' && i > 0 && i < text.length - 1 && text[i - 1].isDigit() && text[i + 1].isDigit())
  }

  fun sentenceAround(text: String, range: IntRange): String {
    var start = range.first
    while (start > 0 && !endsSentence(text, start - 1)) start--
    var end = range.last + 1
    while (end < text.length && !endsSentence(text, end)) end++
    var s = text.substring(start, end).trim()
    if (s.length > 180) {
      val from = (range.first - start - 60).coerceAtLeast(0)
      s = text.substring(start + from, minOf(end, start + from + 170)).trim() + "…"
      if (from > 0) s = "…$s"
    }
    return s
  }
}
