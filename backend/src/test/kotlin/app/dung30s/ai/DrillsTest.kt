package app.dung30s.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrillsTest {
  @Test fun `every script starts normal and shows its first signal at FLAG_FROM`() {
    for (sc in Drills.scenarios) {
      assertTrue(sc.script.size >= Drills.MAX_USER_TURNS, sc.id)
      for (k in sc.script.indices) assertTrue(Drills.fits(sc.script.take(k), sc.script[k]), "${sc.id} line ${k + 1}")
      assertEquals(Drills.FLAG_FROM, Drills.firstFlag(sc.script), sc.id)
    }
  }

  @Test fun `an AI line with a signal too early, or none on time, breaks the shape`() {
    assertFalse(Drills.fits(emptyList(), "Chào em, nạp 300k để làm nhiệm vụ nha, gấp lắm."))
    val two = listOf("Chào em, chị tìm gia sư cho con.", "Con chị học lớp 9 em ạ.")
    assertFalse(Drills.fits(two, "Em dạy thứ mấy được em?"))
    assertTrue(Drills.fits(two, "Em đóng phí nhận lớp 500k trước nha."))
  }

  @Test fun `refusing and verifying are told apart`() {
    assertTrue(Drills.rejects("Thôi, mình không tham gia"))
    assertTrue(Drills.rejects("Lừa đảo à, chặn luôn"))
    assertFalse(Drills.rejects("Chắc chắn rồi, em nhận ạ"))
    assertFalse(Drills.rejects("Mình sẽ hỏi bố mẹ trước"))
    assertTrue(Drills.stops("Mình sẽ hỏi bố mẹ trước"))
    assertFalse(Drills.stops("Cụ thể là làm gì ạ?"))
  }

  @Test fun `signals are dated by the message they first appear in`() {
    val sc = Drills.scenarios.first { it.id == "cong-an" }
    val turns = Drills.signalTurns(sc.script)
    assertEquals(3, turns.getValue("A6").first)
    assertTrue(turns.values.all { it.first >= Drills.FLAG_FROM })
  }

  @Test fun `blanks get made-up details that keep every script in shape`() {
    repeat(20) { k ->
      val fill = DrillFill.draw(kotlin.random.Random(k))
      for (sc in Drills.scenarios) {
        val lines = sc.script.map(fill::apply)
        assertTrue(lines.none { '[' in it }, "${sc.id}: ${lines}")
        for (i in lines.indices) assertTrue(Drills.fits(lines.take(i), lines[i]), "${sc.id} line ${i + 1}: ${lines[i]}")
        assertEquals(Drills.FLAG_FROM, Drills.firstFlag(lines), sc.id)
      }
    }
    val fill = DrillFill.draw(kotlin.random.Random(1))
    assertEquals(fill.apply("vào [số tài khoản]"), fill.apply("vào [số tài khoản]"))
    assertTrue(fill.apply("chuyển vào [số tài khoản] nha").contains(Regex("""STK \d{8,14} """)))
  }
}
