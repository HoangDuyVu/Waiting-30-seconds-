package app.dung30s.risk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RiskScorerTest {
  private fun ev(vararg codes: String) = codes.map { Evidence(it, "x") }

  @Test fun `any group A signal is the top level`() = assertEquals(3, RiskScorer.score(ev("A1")).level)

  @Test fun `two strong signals reach the top level`() = assertEquals(3, RiskScorer.score(ev("B1", "B3")).level)

  @Test fun `one strong signal is suspicious`() = assertEquals(2, RiskScorer.score(ev("B1")).level)

  @Test fun `three weak signals are suspicious`() = assertEquals(2, RiskScorer.score(ev("C1", "C2", "C4")).level)

  @Test fun `nothing found is never safe, only unclear`() {
    val r = RiskScorer.score(emptyList())
    assertEquals(1, r.level)
    assertEquals("Chưa thấy dấu hiệu rõ", r.label)
  }

  @Test fun `same evidence twice counts once`() = assertEquals(3, RiskScorer.score(ev("B1", "B1")).points)
}

class QuoteVerifierTest {
  private val msg = "Tôi là cán bộ Công an quận 5. Em phải chuyển 15.000.000đ vào tài khoản tạm giữ để xác minh!"

  @Test fun `exact quote passes`() = assertTrue(QuoteVerifier.appearsIn("chuyển 15.000.000đ vào tài khoản tạm giữ", msg))

  @Test fun `quote without tone marks and with other spacing passes`() = assertTrue(QuoteVerifier.appearsIn("chuyen 15.000.000d vao  tai khoan tam giu", msg))

  @Test fun `two fragments joined by ellipsis pass`() = assertTrue(QuoteVerifier.appearsIn("cán bộ Công an quận 5 … để xác minh", msg))

  @Test fun `invented quote is rejected`() = assertFalse(QuoteVerifier.appearsIn("đọc mã OTP cho tôi", msg))

  @Test fun `too short quote is rejected`() = assertFalse(QuoteVerifier.appearsIn("em", msg))
}

class RuleDetectorTest {
  private fun codes(text: String) = RuleDetector.scan(text).map { it.code }.toSet()

  @Test fun `police impersonation`() {
    val c = codes("Tôi là cán bộ Công an quận 5. Tài khoản của em liên quan rửa tiền. Em phải chuyển 15.000.000đ vào tài khoản tạm giữ để xác minh trong 30 phút, nếu không sẽ bị khởi tố. Không được nói với gia đình.")
    assertTrue(c.containsAll(listOf("A3", "A4", "A6", "B1")), c.toString())
  }

  @Test fun `task scam typed without tone marks`() {
    val c = codes("Chi ben tuyen CTV nha, lam nhiem vu like don huong hoa hong 300-500k/ngay. Em nap 200k lam nhiem vu dau tien. Them Telegram chi de nhan nhiem vu.")
    assertTrue(c.containsAll(listOf("B3", "B4", "B6")), c.toString())
  }

  @Test fun `otp request`() = assertTrue("A1" in codes("Em đọc giúp anh mã OTP vừa gửi về điện thoại để nâng hạn mức nhé."))

  @Test fun `friend asking to borrow money has no decisive signal`() {
    val c = codes("Ê mày ơi cho tao mượn 500k tới thứ 6 tao trả nha, tháng này tao kẹt quá.")
    assertTrue(c.none { it.startsWith("A") }, c.toString())
  }

  @Test fun `quotes come from the original text with tone marks`() {
    val ev = RuleDetector.scan("Anh ơi, chuyển gấp giúp em nhé.").first { it.code == "B1" }
    assertTrue(ev.quote.contains("chuyển gấp"))
  }
}

class LinkCheckerTest {
  @Test fun `official domain is fine`() = assertFalse(LinkChecker.check("https://momo.vn/khuyen-mai").suspicious)

  @Test fun `brand name on another domain is flagged`() {
    val r = LinkChecker.check("https://momo-hoantien.xyz/nhan")
    assertTrue(r.suspicious)
    assertTrue(r.reasons.any { it.contains("momo") })
  }

  @Test fun `shortener is flagged`() = assertTrue(LinkChecker.check("bit.ly/abc123").suspicious)

  @Test fun `links are extracted from text`() = assertEquals(listOf("vietcombank-xacthuc.top/login"), LinkChecker.extractUrls("Truy cập vietcombank-xacthuc.top/login để xác thực."))
}

class TextFoldTest {
  @Test fun `fold keeps length and removes tone marks`() {
    val s = "Đừng chuyển tiền GẤP"
    assertEquals(s.length, TextFold.fold(s).length)
    assertEquals("dung chuyen tien gap", TextFold.fold(s))
  }
}
