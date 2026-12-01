package app.dung30s.chat

import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.common.Redact
import app.dung30s.common.TtlStore
import app.dung30s.config.AppProperties
import app.dung30s.risk.ProbeQuestions
import app.dung30s.security.Guard
import app.dung30s.common.Json
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.HttpStatus
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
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
  /** Tofu's probe questions already answered in this session (question id -> option id): never asked again. */
  val answered = LinkedHashMap<String, String>()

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
    if (recent.isEmpty() && olderCount == 0 && answered.isEmpty()) return null
    while (true) {
      val text = buildString {
        if (answered.isNotEmpty()) {
          append("Đã trả lời (không hỏi lại): ")
          append(answered.mapNotNull { (qid, oid) -> ProbeQuestions.get(qid)?.let { q -> "${q.text} → ${q.options.firstOrNull { it.id == oid }?.label ?: oid}" } }.joinToString("; "))
          append(".\n")
        }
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

  fun snapshot() = ChatMemoryData(turns, recent.toList(), olderCount, olderMaxLevel, olderMaxLabel, olderScams.toList(), answered.toMap())

  companion object {
    fun of(userId: UUID, d: ChatMemoryData) = ChatMemory(userId).apply {
      turns = d.turns; recent.addAll(d.recent); olderCount = d.olderCount
      olderMaxLevel = d.olderMaxLevel; olderMaxLabel = d.olderMaxLabel; olderScams.addAll(d.olderScams); answered.putAll(d.answered)
    }
  }
}

/** The saved form of a [ChatMemory]: notes only (snippets already masked), never the messages. */
data class ChatMemoryData(
  val turns: Int = 0,
  val recent: List<TurnNote> = emptyList(),
  val olderCount: Int = 0,
  val olderMaxLevel: Int = 0,
  val olderMaxLabel: String = "",
  val olderScams: List<String> = emptyList(),
  val answered: Map<String, String> = emptyMap(),
)

@Entity
@Table(name = "chat_memories")
class ChatMemoryRow(
  @Id val id: String,
  @Column(name = "user_id") val userId: UUID,
  @Column(name = "memory_json") var memoryJson: String,
  @Column(name = "updated_at") var updatedAt: Instant = Instant.now(),
)

interface ChatMemoryRepository : JpaRepository<ChatMemoryRow, String> {
  fun findByUserIdOrderByUpdatedAtDesc(userId: UUID): List<ChatMemoryRow>

  @Transactional
  fun deleteByUserId(userId: UUID)
}

/** Where the notes of a user's recent sessions are kept, so a chat can be continued later. */
interface ChatNotesStore {
  fun load(key: String): ChatMemoryData?

  /** Saves one session's notes and keeps only the user's [keep] most recently used sessions. */
  fun save(key: String, userId: UUID, data: ChatMemoryData, keep: Int)

  fun forget(userId: UUID)
}

@Component
class DbChatNotes(private val repo: ChatMemoryRepository) : ChatNotesStore {
  override fun load(key: String) = repo.findById(key).orElse(null)?.let { runCatching { Json.read<ChatMemoryData>(it.memoryJson) }.getOrNull() }

  override fun save(key: String, userId: UUID, data: ChatMemoryData, keep: Int) {
    val row = repo.findById(key).orElse(null) ?: ChatMemoryRow(key, userId, "")
    row.memoryJson = Json.write(data).take(8000)
    row.updatedAt = Instant.now()
    repo.save(row)
    repo.findByUserIdOrderByUpdatedAtDesc(userId).drop(keep).forEach { repo.delete(it) }
  }

  override fun forget(userId: UUID) = repo.deleteByUserId(userId)
}

/** The same in memory, for tests. */
class InMemoryChatNotes : ChatNotesStore {
  private val rows = java.util.concurrent.ConcurrentHashMap<String, Triple<UUID, ChatMemoryData, Long>>()
  private var clock = 0L

  override fun load(key: String) = rows[key]?.second

  @Synchronized
  override fun save(key: String, userId: UUID, data: ChatMemoryData, keep: Int) {
    rows[key] = Triple(userId, data, ++clock)
    rows.entries.filter { it.value.first == userId }.sortedByDescending { it.value.third }.drop(keep).forEach { rows.remove(it.key) }
  }

  override fun forget(userId: UUID) { rows.entries.removeIf { it.value.first == userId } }

  fun keys(): Set<String> = rows.keys
}

/** Chat sessions and the per-message limits (characters, screenshots, image size, messages per session). */
@Service
class ChatSessions(private val props: AppProperties, private val saved: ChatNotesStore) {
  private val store = TtlStore<ChatMemory>(Duration.ofMinutes(props.chat.sessionMinutes))
  private val c get() = props.chat

  private fun key(userId: UUID, sessionId: String?) = "$userId:${sessionId?.take(64)?.ifBlank { null } ?: "default"}"

  /** From memory, else from the saved notes (a chat continued later or after a restart), else a new session. */
  private fun memory(userId: UUID, sessionId: String?): ChatMemory {
    val k = key(userId, sessionId)
    store.get(k)?.let { return it }
    val loaded = if (sessionId.isNullOrBlank()) null else saved.load(k)?.let { ChatMemory.of(userId, it) }
    return (loaded ?: ChatMemory(userId)).also { store.put(k, it) }
  }

  /** Saves the notes of this session and keeps only the user's [KEEP_SESSIONS] most recent ones. */
  private fun persist(userId: UUID, sessionId: String?, m: ChatMemory) {
    if (sessionId.isNullOrBlank()) return
    saved.save(key(userId, sessionId), userId, m.snapshot(), KEEP_SESSIONS)
  }

  fun forget(userId: UUID) = saved.forget(userId)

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
    persist(userId, sessionId, m)
    return m
  }

  /** The compressed memory of earlier messages, wrapped as data for the model. */
  fun context(userId: UUID, sessionId: String?): String? = memory(userId, sessionId).render(c.contextChars)

  fun remember(userId: UUID, sessionId: String?, note: TurnNote) {
    val m = memory(userId, sessionId)
    m.add(note.copy(snippet = snippet(note.snippet)), c.contextTurns)
    persist(userId, sessionId, m)
  }

  /** The probe questions already answered in this session (question id -> option id). */
  fun answered(userId: UUID, sessionId: String?): Map<String, String> = memory(userId, sessionId).answered.toMap()

  /** Keeps the answers of a finished check, so the next message of the session does not ask them again. */
  fun rememberAnswers(userId: UUID, sessionId: String?, answers: Map<String, String>) {
    val valid = answers.filter { (qid, oid) -> ProbeQuestions.get(qid)?.options?.any { it.id == oid } == true }
    if (valid.isEmpty()) return
    val m = memory(userId, sessionId)
    m.answered.putAll(valid)
    persist(userId, sessionId, m)
  }

  fun view(userId: UUID, sessionId: String?): SessionView = memory(userId, sessionId).view(c.maxTurns, c.contextChars)

  companion object {
    /** Chats a user can come back to (the app keeps the same number on the device). */
    const val KEEP_SESSIONS = 2
    val IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")

    /** First 80 characters, numbers masked and tag-like text defanged: enough to say "the message about X". */
    fun snippet(text: String): String {
      val one = Guard.defang(Redact.text(text.replace(Regex("\\s+"), " ").trim()))
      return if (one.length <= 80) one else one.take(79).trimEnd() + "…"
    }
  }
}
