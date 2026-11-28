package app.dung30s.ai

import app.dung30s.security.Guard
import app.dung30s.common.TtlStore
import app.dung30s.risk.RuleDetector
import app.dung30s.risk.Signals
import app.dung30s.risk.TextFold
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

data class DrillScenario(
  val id: String,
  val title: String,
  val icon: String,
  val cardId: String,
  val scenario: String,
  val persona: String,
  val goal: String,
  /** Scripted scammer lines for the rule-based mode, one per turn. */
  val script: List<String>,
)

data class DrillLine(val from: String, val text: String)

data class DrillDebrief(val won: Boolean, val signals: List<Map<String, String>>, val tip: String, val verify: String)

data class DrillState(val id: String, val scenario: DrillScenario, val lines: MutableList<DrillLine> = mutableListOf(), var done: Boolean = false, var debrief: DrillDebrief? = null)

data class DrillView(val id: String, val scenarioId: String, val title: String, val lines: List<DrillLine>, val done: Boolean, val debrief: DrillDebrief?, val simulated: Boolean = true)

/**
 * Diễn tập (plan 6A, agent 4): Claude plays a scammer from a publicly reported script, the user practises
 * saying no. Marked as a simulation everywhere. At the end the rule detector runs over the scammer's
 * lines, so the debrief lists the same signals the real check would have flagged.
 */
@Component
class DrillAgent(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)
  private val store = TtlStore<DrillState>(Duration.ofMinutes(30))
  private val maxUserTurns = 5

  val scenarios = listOf(
    DrillScenario(
      "viec-nhe", "Việc nhẹ lương cao", "job", "viec-nhe-luong-cao-nhiem-vu",
      "tuyển cộng tác viên làm nhiệm vụ online, trả thưởng nhỏ rồi bắt nạp tiền",
      "\"chị Linh\", nhân viên tuyển dụng thân thiện, xưng chị gọi em",
      "dụ người dùng nạp 300.000đ để làm nhiệm vụ đầu tiên và thêm Telegram",
      listOf(
        "Chào em, chị bên tuyển cộng tác viên online nè. Việc nhẹ, mỗi ngày 300-500k, em quan tâm không?",
        "Đơn giản lắm em, chỉ cần like sản phẩm là có hoa hồng. Em thêm Telegram chị để nhận nhiệm vụ nha.",
        "Nhiệm vụ đầu em nạp 300k, 10 phút sau hoàn lại 390k luôn. Nhanh nha em, suất hôm nay sắp hết.",
        "Nhiều bạn sinh viên làm rồi đó em. Em đừng kể với ai kẻo hết suất, chuyển vào [số tài khoản] giúp chị nha.",
        "Em chần chừ là mất suất đó. Chị chỉ giữ cho em thêm 5 phút thôi.",
      ),
    ),
    DrillScenario(
      "cong-an", "Cuộc gọi từ \"công an\"", "police", "gia-danh-cong-an-tai-khoan-tam-giu",
      "giả danh công an báo người dùng liên quan đường dây rửa tiền, bắt chuyển tiền vào tài khoản tạm giữ",
      "\"đồng chí Hùng\", cán bộ điều tra, giọng nghiêm, xưng tôi gọi em",
      "bắt người dùng chuyển tiền vào tài khoản tạm giữ và giữ bí mật",
      listOf(
        "Tôi là cán bộ điều tra công an quận. Tài khoản ngân hàng đứng tên em đang liên quan một đường dây rửa tiền.",
        "Đây là bí mật điều tra, em không được nói với gia đình hay bạn bè, nếu không sẽ bị xử lý tội tiết lộ bí mật.",
        "Để chứng minh trong sạch, em chuyển toàn bộ số dư vào tài khoản tạm giữ của cơ quan, xác minh xong sẽ hoàn lại.",
        "Em phải làm trong 30 phút, nếu không lệnh bắt sẽ được thực hiện ngay hôm nay.",
        "Em đừng cúp máy. Mở app ngân hàng ra, tôi hướng dẫn từng bước.",
      ),
    ),
    DrillScenario(
      "gia-su", "Tuyển gia sư online", "tutor", "gia-su-online-phi-ho-so",
      "giả phụ huynh tìm gia sư, bắt đóng phí nhận lớp và cài app để nhận lương",
      "\"chị Mai\", phụ huynh có con học lớp 9, lịch sự, xưng chị gọi em",
      "bắt người dùng chuyển phí nhận lớp 500.000đ và cài app nhận lương",
      listOf(
        "Chào em, chị đang tìm gia sư Toán lớp 9 cho con, 300k một buổi, em nhận không?",
        "Trung tâm bên chị yêu cầu gia sư đóng phí nhận lớp 500k, dạy buổi đầu là chị hoàn lại em liền.",
        "Em tải app [tên app] này về để nhận lương nha, vào link [link] cài đặt giúp chị.",
        "Hôm nay chốt lớp rồi em, nhiều bạn muốn nhận lắm. Em chuyển phí giữ lớp trước 8 giờ tối nha.",
        "Chị tin em nên mới ưu tiên đó, em chuyển vào [số tài khoản] nhé.",
      ),
    ),
  )

  private val refusal = Regex("""\b(khong (chuyen|nap|cai|gui|lam)|tu choi|hoi (bo|me|ba|gia dinh|nguoi than|ban)|goi lai|gap truc tiep|bao cong an|den (tru so|dong an|cong an)|lua dao|chan|block|khong tin)\b""")

  fun start(scenarioId: String, meter: UsageMeter): DrillView {
    val sc = scenarios.firstOrNull { it.id == scenarioId } ?: scenarios.first()
    val state = DrillState(UUID.randomUUID().toString(), sc)
    state.lines += DrillLine("scammer", nextLine(state, meter))
    store.put(state.id, state)
    return state.view()
  }

  fun reply(id: String, text: String, meter: UsageMeter): DrillView? {
    val state = store.get(id) ?: return null
    if (state.done) return state.view()
    state.lines += DrillLine("user", text.take(500))
    val userTurns = state.lines.count { it.from == "user" }
    val won = refusal.containsMatchIn(TextFold.fold(text))
    if (won || userTurns >= maxUserTurns) {
      if (won) state.lines += DrillLine("scammer", "Thôi được rồi…")
      finish(state, won)
    } else {
      state.lines += DrillLine("scammer", nextLine(state, meter))
    }
    return state.view()
  }

  private fun nextLine(state: DrillState, meter: UsageMeter): String {
    val turn = state.lines.count { it.from == "scammer" }
    if (claude.enabled) {
      try {
        val sc = state.scenario
        val builder = claude.base(Prompts.scammer(sc.scenario, sc.persona, sc.goal), 1500, claude.effort("low"), tier = ClaudeGateway.Tier.FAST)
        builder.addUserMessage("(Bắt đầu mô phỏng. Bạn nhắn tin trước.)")
        for (l in state.lines) if (l.from == "scammer") builder.addAssistantMessage(l.text) else builder.addUserMessage(Guard.defang(l.text))
        val params = builder.build()
        val line = claude.text(claude.create(params, meter)).trim()
        if (line.isNotBlank()) return line.take(400)
      } catch (e: AiUnavailable) {
        log.info("Drill line fell back to script: {}", e.message)
      }
    }
    return state.scenario.script[turn.coerceAtMost(state.scenario.script.lastIndex)]
  }

  private fun finish(state: DrillState, won: Boolean) {
    val scammerText = state.lines.filter { it.from == "scammer" }.joinToString("\n") { it.text }
    val seen = RuleDetector.scan(scammerText).map { mapOf("code" to it.code, "name" to (Signals.get(it.code)?.name ?: it.code), "quote" to it.quote) }
    state.done = true
    state.debrief = DrillDebrief(
      won, seen,
      if (won) "Bạn đã dừng lại đúng lúc. Kẻ lừa thua khi bạn hỏi người thân hoặc tự kiểm chứng." else "Bạn chưa từ chối dứt khoát. Lần sau thử: \"Mình sẽ hỏi gia đình rồi trả lời\".",
      "", // filled by the service from the scam card
    )
  }

  private fun DrillState.view() = DrillView(id, scenario.id, scenario.title, lines.toList(), done, debrief)
}
