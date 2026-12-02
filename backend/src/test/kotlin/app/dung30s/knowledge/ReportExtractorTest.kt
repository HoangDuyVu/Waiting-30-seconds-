package app.dung30s.knowledge

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportExtractorTest {
  private fun kinds(text: String) = ReportExtractor.extract(text).map { it.kind to it.norm }

  @Test fun `phone with +84 and spaces`() = assertEquals(listOf("PHONE" to "0912345678"), kinds("báo giúp số +84 912 345 678 này lừa mình"))

  @Test fun `account with bank name`() {
    val f = ReportExtractor.extract("nó bắt chuyển vào STK 1903 5566 7788 Techcombank").single()
    assertEquals("ACCOUNT", f.kind)
    assertEquals("190355667788", f.norm)
    assertEquals("Techcombank", f.bank)
  }

  @Test fun `ten-digit account after stk is an account, not a phone`() =
    assertEquals(listOf("ACCOUNT" to "0123456789"), kinds("stk 0123456789 vcb"))

  @Test fun `money and amounts are skipped`() {
    assertTrue(kinds("mình mất 2.500.000đ và 500k").isEmpty())
    assertTrue(kinds("chuyển 3000000 vnd").isEmpty())
  }

  @Test fun `links become their host`() =
    assertEquals(listOf("LINK" to "momo-hoantien.xyz"), kinds("vào https://www.momo-hoantien.xyz/nhan-tien?id=1 để nhận"))

  @Test fun `several values at once`() {
    val k = kinds("Số 0987654321 gọi mình, bảo chuyển vào tk 123456789012 MB, link bit.ly/abc")
    assertTrue(("PHONE" to "0987654321") in k, k.toString())
    assertTrue(("ACCOUNT" to "123456789012") in k, k.toString())
    assertTrue(k.any { it.first == "LINK" }, k.toString())
  }

  @Test fun `invalid values do not normalize`() {
    assertNull(ReportExtractor.normalize("PHONE", "12345"))
    assertNull(ReportExtractor.normalize("ACCOUNT", "12a"))
    assertNull(ReportExtractor.normalize("LINK", "abc"))
  }

  @Test fun `the cue nearest the number decides phone or account`() {
    assertEquals(
      listOf("ACCOUNT" to "190311223344", "PHONE" to "0933111222"),
      kinds("Chuyển vào STK 1903 1122 3344 Techcombank hoặc gọi chị 0933 111 222 nha"),
    )
    // A phone number used as an account number (MB, MoMo) stays an account.
    assertEquals(listOf("ACCOUNT" to "0933111222"), kinds("Gọi rồi thì chuyển vào STK 0933111222 MB nhé"))
  }
}
