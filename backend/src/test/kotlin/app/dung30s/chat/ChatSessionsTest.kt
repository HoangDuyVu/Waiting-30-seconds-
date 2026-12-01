package app.dung30s.chat

import app.dung30s.common.BadInput
import app.dung30s.config.AppProperties
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatSessionsTest {
  private val notes = InMemoryChatNotes()
  private val chats = ChatSessions(AppProperties(), notes)
  private val user = UUID.randomUUID()

  private fun note(i: Int, level: Int = 3) =
    TurnNote("check", if (level == 3) "Rất nguy hiểm" else "Đáng ngờ", "Chiêu số $i", listOf("Đòi chuyển tiền gấp", "Đe dọa"), "Tin nhắn số $i gửi STK 0123456789 nhờ chuyển " + "x".repeat(200), level)

  @Test fun `message limits`() {
    chats.checkMessage("a".repeat(1000))
    assertFailsWith<BadInput> { chats.checkMessage("a".repeat(1001)) }
    chats.checkMessage("", List(3) { ImageIn("AAAA", "image/jpeg") })
    assertFailsWith<BadInput> { chats.checkMessage("", List(4) { ImageIn("AAAA", "image/jpeg") }) }
    assertFailsWith<BadInput> { chats.checkMessage("", listOf(ImageIn("A".repeat(3_000_000), "image/jpeg"))) }
    assertFailsWith<BadInput> { chats.checkMessage("", listOf(ImageIn("AAAA", "application/pdf"))) }
  }

  @Test fun `a session stops at max turns`() {
    val s = "s-turns"
    repeat(20) { chats.countTurn(user, s) }
    assertFailsWith<SessionFull> { chats.countTurn(user, s) }
    chats.countTurn(user, "another") // a new session starts from zero
  }

  @Test fun `memory is compressed and bounded`() {
    val s = "s-memory"
    assertNull(chats.context(user, s))
    repeat(10) { chats.remember(user, s, note(it + 1, if (it == 0) 3 else 2)) }
    val ctx = chats.context(user, s)!!
    assertTrue(ctx.length <= 800, ctx)
    // the oldest seven are merged into one line, with the highest level kept
    assertTrue(ctx.startsWith("Trước đó: 7 tin, cao nhất Rất nguy hiểm"), ctx)
    assertEquals(3, ctx.lines().count { it.startsWith("Tin ·") }, ctx)
    // snippets are short and numbers are masked
    assertFalse("0123456789" in ctx, ctx)
    assertTrue(ctx.lines().drop(1).all { it.length < 260 }, ctx)
    val v = chats.view(user, s)
    assertEquals(10, v.remembered)
    assertEquals(7, v.compressed)
  }

  @Test fun `sessions of different users are separate`() {
    chats.remember(user, "same", note(1))
    assertNull(chats.context(UUID.randomUUID(), "same"))
  }

  @Test fun `a chat can be continued after a restart, and only the two latest are kept`() {
    chats.countTurn(user, "old")
    chats.remember(user, "old", note(1))
    chats.countTurn(user, "mid")
    chats.remember(user, "mid", note(2))
    chats.countTurn(user, "new")
    chats.remember(user, "new", note(3))

    val restarted = ChatSessions(AppProperties(), notes)
    val ctx = restarted.context(user, "new")!!
    assertTrue("Chiêu số 3" in ctx)
    assertFalse("0123456789" in ctx, "numbers stay masked in saved notes")
    assertEquals(1, restarted.view(user, "new").turns)
    assertTrue("Chiêu số 2" in restarted.context(user, "mid")!!)
    assertNull(restarted.context(user, "old"), "the oldest session was dropped")
    assertEquals(2, notes.keys().size)

    restarted.forget(user)
    assertTrue(notes.keys().isEmpty())
  }

  @Test fun `answered questions are kept, shown in the context and survive a restart`() {
    val s = "s-answers"
    chats.countTurn(user, s)
    chats.rememberAnswers(user, s, mapOf("met" to "never", "secret" to "yes", "bogus" to "x", "urgent" to "nope"))
    assertEquals(mapOf("met" to "never", "secret" to "yes"), chats.answered(user, s))
    val ctx = chats.context(user, s)!!
    assertTrue(ctx.startsWith("Đã trả lời (không hỏi lại):"), ctx)
    assertTrue("Chưa từng gặp" in ctx, ctx)
    assertEquals(mapOf("met" to "never", "secret" to "yes"), ChatSessions(AppProperties(), notes).answered(user, s))
    assertTrue(chats.answered(user, "other").isEmpty())
  }
}
