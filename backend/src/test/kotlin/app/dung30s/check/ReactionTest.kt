package app.dung30s.check

import app.dung30s.ai.ReactionJudge
import app.dung30s.ai.ReactionKind
import app.dung30s.common.Json
import app.dung30s.knowledge.CardSeed
import app.dung30s.knowledge.toEntity
import app.dung30s.risk.QuoteVerifier
import app.dung30s.risk.RiskResult
import org.springframework.core.io.ClassPathResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReactionTest {
  private fun kind(reply: String) = ReactionJudge.byRules(reply).kind

  @Test fun `dodging verification is evasive and quoted`() {
    val reply = "Thôi anh đang ở nước ngoài, không gọi được đâu, sóng yếu lắm. Em chuyển trước đi."
    val r = ReactionJudge.byRules(reply)
    assertEquals(ReactionKind.EVASIVE, r.kind)
    assertTrue(r.evidence.any { it.code == "B9" })
    r.evidence.forEach { assertTrue(QuoteVerifier.appearsIn(it.quote, reply), it.quote) }
  }

  @Test fun `refusing cash on delivery is evasive`() = assertEquals(ReactionKind.EVASIVE, kind("Shop không nhận COD bạn ơi, chuyển cọc mới giữ hàng"))

  @Test fun `threats and urgency are pressure`() = assertEquals(ReactionKind.PRESSURE, kind("Nếu không chuyển trong 30 phút thì sẽ bị khởi tố"))

  @Test fun `agreeing to be checked is cooperative`() {
    assertEquals(ReactionKind.COOPERATIVE, kind("Được em, em cứ đến xem phòng chiều nay nhé"))
    assertEquals(ReactionKind.COOPERATIVE, kind("Ok bạn, nhận hàng rồi trả tiền cũng được"))
  }

  @Test fun `asking for the OTP in the reply is still caught`() {
    val r = ReactionJudge.byRules("Ừ gọi cũng được, nhưng đọc mã OTP vừa gửi cho anh trước đã")
    assertTrue(r.evidence.any { it.code == "A1" }, r.evidence.toString())
    assertFalse(r.kind == ReactionKind.COOPERATIVE)
  }

  @Test fun `every card has sources and reaction tests`() {
    val cards = ClassPathResource("data/cards.json").inputStream.use {
      Json.mapper.readValue<List<CardSeed>>(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, CardSeed::class.java))
    }.map { it.toEntity() }
    cards.forEach { c ->
      assertTrue(c.sources.isNotEmpty() && c.sources.all { it.url.startsWith("https://") }, c.id)
      assertTrue(c.tests.size in 1..3, c.id)
    }
  }

  @Test fun `verdict is direct and never calls a message safe`() {
    val v = Verdicts.of(RiskResult(1, 0, emptyList(), emptyList()), emptyList(), null, 0)
    assertTrue("chưa đủ để nói là an toàn" in v, v)
    assertEquals(3, Verdicts.tests(null, listOf("B5", "B2")).size)
  }
}
