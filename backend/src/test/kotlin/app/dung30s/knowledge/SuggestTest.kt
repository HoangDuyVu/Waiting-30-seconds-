package app.dung30s.knowledge

import app.dung30s.ai.Suggestion
import app.dung30s.ai.SuggestRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SuggestTest {
  private fun s(title: String?, note: String? = null) = Suggestion("https://vnexpress.net/a", "vnexpress.net", "ARTICLE", title, null, note)

  @Test fun `pasted links are normalized, non-links refused`() {
    assertEquals("https://youtube.com/watch?v=abcdefghijk", SuggestLinks.normalize("  youtube.com/watch?v=abcdefghijk "))
    assertEquals("https://tienphong.vn/bai.html", SuggestLinks.normalize("https://tienphong.vn/bai.html"))
    assertEquals("https://Tienphong.vn/A", SuggestLinks.normalize("HTTPS://Tienphong.vn/A"))
    assertNull(SuggestLinks.normalize("chiêu lừa mới nè"))
    assertNull(SuggestLinks.normalize("localhost"))
    assertNull(SuggestLinks.normalize(""))
  }

  @Test fun `links that hide their target or imitate a brand are filtered by code`() {
    assertNotNull(SuggestRules.linkProblem("http://tienphong.vn/bai.html"))
    assertNotNull(SuggestRules.linkProblem("https://bit.ly/3abcd"))
    assertNotNull(SuggestRules.linkProblem("https://192.168.1.10/video"))
    assertNotNull(SuggestRules.linkProblem("https://vietcombank-hoantien.top/login"))
    assertNull(SuggestRules.linkProblem("https://www.youtube.com/watch?v=abcdefghijk"))
    assertNull(SuggestRules.linkProblem("https://vnexpress.net/canh-bao-lua-dao-123.html"))
  }

  @Test fun `rules alone never reject on topic, they only flag what to look at`() {
    assertEquals("OK", SuggestRules.screen(s("Cảnh báo chiêu lừa đảo giả danh công an")).verdict)
    assertEquals("UNSURE", SuggestRules.screen(s(null)).verdict)
    assertEquals("UNSURE", SuggestRules.screen(s("Khóa học kiếm tiền online thu nhập cao, đăng ký ngay")).verdict)
    assertEquals("UNSURE", SuggestRules.screen(s("Review quán phở ngon buổi chiều")).verdict)
    // The note is the suggester's claim: alone it never makes a link OK (it could be any video).
    assertEquals("UNSURE", SuggestRules.screen(s("Never Gonna Give You Up (Official Video)", note = "Video cảnh báo chiêu lừa đảo")).verdict)
    assertEquals("OK", SuggestRules.screen(s("Cảnh báo lừa đảo việc nhẹ lương cao", note = "hay lắm")).verdict)
  }
}
