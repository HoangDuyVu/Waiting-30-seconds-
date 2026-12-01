package app.dung30s.ai

import app.dung30s.risk.ProbeQuestions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnswerReaderTest {
  private fun rules(qid: String, text: String) = AnswerReader.byRules(ProbeQuestions.get(qid)!!, text)

  @Test fun `typed answers map to the option they mean`() {
    assertEquals("never", rules("met", "Chưa gặp bao giờ, chỉ nói chuyện qua Zalo"))
    assertEquals("yes", rules("met", "bạn cùng lớp của mình"))
    assertEquals("unsure", rules("met", "không chắc lắm"))
    assertEquals("yes", rules("secret", "Họ bảo đừng nói với bố mẹ"))
    assertEquals("no", rules("secret", "không, họ không bảo giữ bí mật"))
    assertEquals("yes", rules("urgent", "bắt chuyển trong 30 phút"))
    assertEquals("no", rules("oncall", "đã cúp máy rồi"))
    assertEquals("other", rules("receiver", "tên người khác"))
    assertEquals("unknown", rules("receiver", "mình chưa xem"))
    assertEquals("more", rules("paid", "rồi, giờ đang bị đòi thêm"))
    assertEquals("no", rules("paid", "chưa chuyển đồng nào"))
  }

  @Test fun `unclear answers stay unmapped`() {
    assertNull(rules("app", "ý bạn là sao?"))
    assertNull(rules("met", "hôm qua trời mưa"))
  }
}
