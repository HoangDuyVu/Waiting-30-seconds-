package app.dung30s.risk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OffTopicTest {
  @Test fun `greetings, tests and keyboard mash are answered without the AI`() {
    assertEquals("greeting", OffTopicRules.precheck("Hi", false)?.kind)
    assertEquals("greeting", OffTopicRules.precheck("  Xin chào! ", false)?.kind)
    assertEquals("greeting", OffTopicRules.precheck("tofu ơi", false)?.kind)
    assertEquals("greeting", OffTopicRules.precheck("test", false)?.kind)
    assertEquals("spam", OffTopicRules.precheck("😂😂😂", false)?.kind)
    assertEquals("spam", OffTopicRules.precheck("aaaaaaaa", false)?.kind)
    assertEquals("spam", OffTopicRules.precheck("sdfghjklzxcv", false)?.kind)
    assertTrue(OffTopicRules.precheck("Hi", false)!!.reply.isNotBlank())
  }

  @Test fun `anything that could be a scam is always checked`() {
    assertNull(OffTopicRules.precheck("Hi", hasImages = true)) // a photo needs the model to look at it
    assertNull(OffTopicRules.precheck("Hi em, chị gửi link nhận quà https://bit.ly/qua", false))
    assertNull(OffTopicRules.precheck("0912345678", false))
    assertNull(OffTopicRules.precheck("Mẹ ơi con bị tai nạn, chuyển gấp 5 triệu", false))
    assertNull(OffTopicRules.precheck("Chào em, bên chị tuyển cộng tác viên online", false))
    assertNull(OffTopicRules.precheck("hahaha", false))
    assertNull(OffTopicRules.precheck("Tối nay cả nhà ăn cơm lúc 7 giờ", false))
    assertTrue(OffTopicRules.mustCheck("Gửi mã OTP cho mình nhé"))
  }

  @Test fun `a question about a number is answered from the reports, a message with a number is checked`() {
    assertEquals(1, LookupQuestion.detect("check số 0347222533 có lừa đảo kh?")?.size)
    assertEquals(1, LookupQuestion.detect("0347222533")?.size)
    assertEquals(1, LookupQuestion.detect("STK 1903 5566 7788 Techcombank có uy tín không")?.size)
    assertEquals(1, LookupQuestion.detect("tra giúp số 0912 345 678")?.size)
    // A message from someone, with a request or a scam signal: the full check.
    assertNull(LookupQuestion.detect("Em nạp 200k vào STK 1903556677 để nhận nhiệm vụ, hoàn 260k ngay nha"))
    assertNull(LookupQuestion.detect("Gọi cho chị số 0912345678 nhé, chị chờ"))
    assertNull(LookupQuestion.detect("link này có lừa không https://bit.ly/abc"))
    assertNull(LookupQuestion.detect("Tối nay cả nhà ăn cơm lúc 7 giờ"))
  }
}
