package app.dung30s.risk

data class ProbeOption(val id: String, val label: String, val signal: String?)

data class ProbeQuestion(val id: String, val text: String, val why: String, val covers: List<String>, val options: List<ProbeOption>)

/** The probe-question bank (plan 5A). The agent chooses which ones to ask; answers become evidence in code. */
object ProbeQuestions {
  val all: List<ProbeQuestion> = listOf(
    ProbeQuestion(
      "met", "Bạn đã gặp người này ngoài đời chưa?", "Kẻ lừa gần như luôn là người lạ, chỉ liên lạc qua mạng.", listOf("B2"),
      listOf(ProbeOption("never", "Chưa từng gặp", "B2"), ProbeOption("yes", "Đã gặp, là người quen", null), ProbeOption("unsure", "Không chắc", "B2")),
    ),
    ProbeQuestion(
      "secret", "Họ có bảo bạn giữ bí mật với gia đình hay ngân hàng không?", "Không ai làm việc đàng hoàng lại cấm bạn hỏi người thân.", listOf("A6"),
      listOf(ProbeOption("yes", "Có", "A6"), ProbeOption("no", "Không", null)),
    ),
    ProbeQuestion(
      "urgent", "Họ có giục làm ngay, có hạn chót không?", "Giục gấp để bạn không kịp suy nghĩ.", listOf("B1"),
      listOf(ProbeOption("yes", "Có, rất gấp", "B1"), ProbeOption("no", "Không", null)),
    ),
    ProbeQuestion(
      "oncall", "Bạn có đang nghe điện thoại với họ lúc này không?", "Kẻ lừa thường giữ máy để điều khiển bạn.", listOf("B8"),
      listOf(ProbeOption("yes", "Có, đang nghe", "B8"), ProbeOption("no", "Không", null)),
    ),
    ProbeQuestion(
      "app", "Họ có bảo cài app, bấm link hay chia sẻ màn hình không?", "Cài app lạ có thể mất quyền điều khiển điện thoại.", listOf("A2"),
      listOf(ProbeOption("yes", "Có", "A2"), ProbeOption("no", "Không", null)),
    ),
    ProbeQuestion(
      "receiver", "Tên tài khoản nhận có khớp với người hoặc tổ chức họ nói không?", "Tổ chức thật không nhận tiền vào tài khoản cá nhân; bạn bè thật dùng tài khoản đúng tên họ.", listOf("B5"),
      listOf(ProbeOption("other", "Tên người khác, không khớp", "B5"), ProbeOption("match", "Khớp đúng tên", null), ProbeOption("unknown", "Chưa xem", "B5")),
    ),
    ProbeQuestion(
      "paid", "Bạn đã chuyển cho họ lần nào chưa?", "Bị đòi chuyển thêm sau lần đầu là dấu hiệu quen thuộc.", listOf("C4"),
      listOf(ProbeOption("no", "Chưa", null), ProbeOption("more", "Rồi, đang bị đòi thêm", "C4")),
    ),
  )

  private val byId = all.associateBy { it.id }

  fun get(id: String) = byId[id]

  /** Default choice when no model picks: the most informative questions whose signals are not already proven. */
  fun pick(found: Set<String>, max: Int = 3): List<ProbeQuestion> {
    val order = listOf("met", "receiver", "secret", "oncall", "urgent", "app", "paid")
    return order.mapNotNull(byId::get).filter { q -> q.covers.none { it in found } }.take(max)
  }

  fun promptTable(): String = all.joinToString("\n") { q -> "- ${q.id}: ${q.text} (làm rõ ${q.covers.joinToString()})" }
}
