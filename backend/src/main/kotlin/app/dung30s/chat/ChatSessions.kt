package app.dung30s.chat

import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.common.Redact
import app.dung30s.common.TtlStore
import app.dung30s.config.AppProperties
import app.dung30s.security.Guard
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import java.time.Duration
import java.util.UUID

class SessionFull(message: String) : ApiException(HttpStatus.TOO_MANY_REQUESTS, message, "session_full")

/** One image in a chat message (base64 without the data: prefix). */
data class ImageIn(val data: String = "", val type: String? = null)

/** What one finished message left behind: built by code from the result, never the full message. */
data class TurnNote(val kind: String, val label: String, val scam: String?, val signals: List<String>, val snippet: String, val level: Int)

/** How much Tofu remembers of this session, shown under the reply ("nhớ 2 tin trước, đã nén 1"). */
data class SessionView(val turns: Int, val maxTurns: Int, val remembered: Int, val compressed: Int, val contextChars: Int)

/**
 * The memory of one chat session with Tofu, compressed as it grows:
 * - the last `contextTurns` messages are kept as short notes (level, scam, signal names, an 80-character snippet
 *   with numbers masked);
 * - older notes are merged into one line (how many, the highest level, which scams);
 * - the whole text never passes `contextChars`.
 * So the context the model gets for message 20 is about as small as for message 4. It lives in memory only and is
 * forgotten `sessionMinutes` after the last message.
 */
class ChatMemory(val userId: UUID) {
  var turns = 0
  val recent = ArrayDeque<TurnNote>()
  var olderCount = 0
  var olderMaxLevel = 0
  var olderMaxLabel = ""
  val olderScams = LinkedHashSet<String>()

  fun add(note: TurnNote, keep: Int) {
    recent.addLast(note)
    while (recent.size > keep) fold(recent.removeFirst())
  }

  private fun fold(n: TurnNote) {
    olderCount++
    if (n.level > olderMaxLevel) { olderMaxLevel = n.level; olderMaxLabel = n.label }
    n.scam?.let { olderScams += it }
  }

  /** The compressed context, or null for the first message of a session. */
  fun render(maxChars: Int): String? {
    if (recent.isEmpty() && olderCount == 0) return null
    while (true) {
      val text = buildString {
        if (olderCount > 0) {
          append("Trước đó: $olderCount tin")
          if (olderMaxLabel.isNotBlank()) append(", cao nhất $olderMaxLabel")
          if (olderScams.isNotEmpty()) append(", chiêu: ${olderScams.take(3).joinToString("; ")}")
          append(".\n")
        }
        recent.forEach { n ->
          append(if (n.kind == "reaction") "Thử phản ứng" else "Tin")
          append(" · ${n.label}")
          n.scam?.let { append(" · $it") }
          if (n.signals.isNotEmpty()) append(" · dấu hiệu: ${n.signals.take(3).joinToString("; ")}")
          if (n.snippet.isNotBlank()) append(" · \"${n.snippet}\"")
          append('\n')
        }
      }.trim()
      if (text.length <= maxChars || recent.isEmpty()) return text.take(maxChars)
      fold(recent.removeFirst())
    }
  }

  fun view(maxTurns: Int, maxChars: Int) = SessionView(turns, maxTurns, recent.size + olderCount, olderCount, render(maxChars)?.length ?: 0)
}

/** Chat sessions and the per-message limits (characters, screenshots, image size, messages per session). */
@Service
class ChatSessions(private val props: AppProperties) {
  private val store = TtlStore<ChatMemory>(Duration.ofMinutes(props.chat.sessionMinutes))
  private val c get() = props.chat

  private fun key(userId: UUID, sessionId: String?) = "$userId:${sessionId?.take(64)?.ifBlank { null } ?: "default"}"

  private fun memory(userId: UUID, sessionId: String?): ChatMemory {
    val k = key(userId, sessionId)
    return store.get(k) ?: ChatMemory(userId).also { store.put(k, it) }
  }

  /** Text and screenshot limits of one message. */
  fun checkMessage(text: String, images: List<ImageIn> = emptyList()) {
    if (text.length > c.maxChars) throw BadInput("Tối đa ${c.maxChars} ký tự mỗi lần. Dán phần quan trọng nhất nhé")
    if (images.size > c.maxImages) throw BadInput("Tối đa ${c.maxImages} ảnh mỗi lần gửi")
    // base64 is 4/3 of the bytes
    if (images.any { it.data.length > c.maxImageKb * 1024L * 4 / 3 }) throw BadInput("Mỗi ảnh tối đa ${c.maxImageKb / 1024}MB")
    if (images.any { (it.type ?: "image/jpeg") !in IMAGE_TYPES }) throw BadInput("Chỉ nhận ảnh JPG, PNG, WebP hoặc GIF")
  }

  /** Counts one message to Tofu; past the cap the user is asked to open a new session. */
  fun countTurn(userId: UUID, sessionId: String?): ChatMemory {
    val m = memory(userId, sessionId)
    if (m.turns >= c.maxTurns) throw SessionFull("Phiên này đã đủ ${c.maxTurns} tin. Mở phiên mới để Tofu xem tiếp nhé")
    m.turns++
    store.put(key(userId, sessionId), m) // refresh the expiry
    return m
  }

  /** The compressed memory of earlier messages, wrapped as data for the model. */
  fun context(userId: UUID, sessionId: String?): String? = memory(userId, sessionId).render(c.contextChars)

  fun remember(userId: UUID, sessionId: String?, note: TurnNote) {
    val m = memory(userId, sessionId)
    m.add(note.copy(snippet = snippet(note.snippet)), c.contextTurns)
  }

  fun view(userId: UUID, sessionId: String?): SessionView = memory(userId, sessionId).view(c.maxTurns, c.contextChars)

  companion object {
    val IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")

    /** First 80 characters, numbers masked and tag-like text defanged: enough to say "the message about X". */
    fun snippet(text: String): String {
      val one = Guard.defang(Redact.text(text.replace(Regex("\\s+"), " ").trim()))
      return if (one.length <= 80) one else one.take(79).trimEnd() + "…"
    }
  }
}
