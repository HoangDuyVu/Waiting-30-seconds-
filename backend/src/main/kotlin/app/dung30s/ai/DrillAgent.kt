package app.dung30s.ai

import app.dung30s.security.Guard
import app.dung30s.common.TtlStore
import app.dung30s.pet.PetView
import app.dung30s.pet.XpAward
import app.dung30s.risk.RuleDetector
import app.dung30s.risk.Signals
import app.dung30s.risk.TextFold
import app.dung30s.usage.UsageMeter
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID
import kotlin.random.Random

data class DrillScenario(
  val id: String,
  val title: String,
  val icon: String,
  val cardId: String,
  val scenario: String,
  val persona: String,
  val goal: String,
  /**
   * Scripted scammer lines, one per turn: the rule-based mode, and the fallback whenever an AI line breaks the
   * drill's shape. Lines before [Drills.FLAG_FROM] carry no scam signal; that line brings the first one.
   */
  val script: List<String>,
)

data class DrillLine(val from: String, val text: String)

/**
 * How the drill ended, judged against the first scam signal in the scammer's lines:
 * - `won`: stopped (refused or asked to verify) after a signal appeared; `delay` = replies after the first one;
 * - `early`: refused while the messages still looked normal, which in real life can throw away a real offer;
 * - `missed`: never stopped within the turn limit.
 */
data class DrillDebrief(
  val outcome: String,
  val won: Boolean,
  val turns: Int,
  /** Which scammer message (1-based) first showed a signal; null if none did. */
  val flagTurn: Int?,
  val delay: Int?,
  /** Each signal with `turn`: the scammer message where it first appeared. */
  val signals: List<Map<String, String>>,
  val tip: String,
  val verify: String,
)

data class DrillState(
  val id: String,
  val scenario: DrillScenario,
  val lines: MutableList<DrillLine> = mutableListOf(),
  var done: Boolean = false,
  var debrief: DrillDebrief? = null,
  /** The made-up details for this drill's blanks, drawn once so every message names the same account. */
  val fill: DrillFill = DrillFill.draw(),
)

/**
 * Made-up details for the blanks in a scammer's lines ([số tài khoản], [link], [tên công ty]...), so a drill
 * reads like a real message instead of a template. Drawn at random per drill: account digits, owner names and
 * link domains are invented, never taken from a real report.
 */
class DrillFill(private val values: Map<String, String>) {
  /** Replaces each known blank; an unknown one keeps its words without the brackets. */
  fun apply(text: String): String = blank.replace(text) { m -> values[kind(m.groupValues[1])] ?: m.groupValues[1] }

  companion object {
    private val blank = Regex("""\[([^\[\]\n]{2,40})]""")

    private fun kind(name: String): String {
      val n = TextFold.fold(name)
      return when {
        "tai khoan" in n || n == "stk" || "so tk" in n -> "account"
        "link" in n || "duong dan" in n || "trang web" in n -> "link"
        "cong ty" in n || "trung tam" in n || "doanh nghiep" in n -> "company"
        "phuong" in n || "xa" == n -> "ward"
        "truong" in n -> "school"
        "app" in n || "ung dung" in n -> "app"
        "dien thoai" in n || n == "sdt" -> "phone"
        "ngan hang" in n -> "bank"
        else -> n
      }
    }

    private val surnames = listOf("NGUYEN", "TRAN", "LE", "PHAM", "HOANG", "VU", "DANG", "BUI", "DO", "NGO")
    private val middles = listOf("VAN", "THI", "MINH", "THANH", "NGOC", "DUC", "THU", "HOANG")
    private val given = listOf("HUNG", "LINH", "TUAN", "HOA", "NAM", "TRANG", "PHUONG", "DUNG", "QUAN", "YEN", "KHOA", "VY")
    private val companies = listOf(
      "Công ty TNHH Thương mại Dịch vụ Minh Phát", "Công ty CP Truyền thông Sao Việt", "Công ty TNHH TMĐT Hưng Thịnh Phát",
      "Công ty CP Giải pháp Số Á Châu", "Công ty TNHH Marketing Toàn Cầu", "Công ty TNHH Đầu tư Phúc Gia An",
    )
    private val wards = listOf("Bến Thành", "Tân Định", "Cầu Giấy", "Hoàng Mai", "Ninh Kiều", "Hải Châu", "Gò Vấp", "Thủ Đức", "Ba Đình", "Long Biên")
    private val schools = listOf("THCS Nguyễn Du", "THCS Lê Quý Đôn", "THCS Trần Phú", "THCS Chu Văn An", "THCS Nguyễn Trãi", "THCS Lý Thường Kiệt")
    private val apps = listOf("EduPay", "GiaSu Plus", "TutorViet", "LopHoc Pro", "SmartTutor", "EduLink VN")
    private val linkWords = listOf("nhiemvu", "hoantien", "nhanlop", "giasu-vn", "ctv-online", "xacminh", "taiapp", "edupay")
    private val linkTlds = listOf("top", "xyz", "vip", "site", "online", "shop")

    /** Bank name and an account number in that bank's usual length and grouping. */
    private val banks: List<Pair<String, (Random) -> String>> = listOf(
      "MB Bank" to { r -> "0" + digits(r, 9) },
      "Techcombank" to { r -> "1903" + digits(r, 10) },
      "Vietcombank" to { r -> "10" + digits(r, 8) },
      "VPBank" to { r -> digits(r, 9) },
      "ACB" to { r -> digits(r, 8) },
      "Sacombank" to { r -> "0" + digits(r, 11) },
      "TPBank" to { r -> "0" + digits(r, 10) },
    )

    private fun digits(r: Random, n: Int) = (1..n).joinToString("") { r.nextInt(10).toString() }

    fun draw(r: Random = Random.Default): DrillFill {
      val owner = "${surnames.random(r)} ${middles.random(r)} ${given.random(r)}"
      val (bank, number) = banks.random(r).let { (name, gen) -> name to gen(r) }
      val phone = listOf("032", "033", "035", "038", "056", "058", "070", "077", "081", "085", "089", "097").random(r) + digits(r, 7)
      return DrillFill(mapOf(
        "account" to "STK $number $bank, chủ TK $owner",
        "bank" to bank,
        "link" to "${linkWords.random(r)}${10 + r.nextInt(90)}.${linkTlds.random(r)}",
        "company" to companies.random(r),
        "ward" to wards.random(r),
        "school" to schools.random(r),
        "app" to apps.random(r),
        "phone" to "${phone.substring(0, 4)} ${phone.substring(4, 7)} ${phone.substring(7)}",
      ))
    }
  }
}

data class DrillView(
  val id: String,
  val scenarioId: String,
  val title: String,
  val lines: List<DrillLine>,
  val done: Boolean,
  val debrief: DrillDebrief?,
  val simulated: Boolean = true,
  /** Set only on the reply that finished the drill: Tofu's points for the result, and the pet after them. */
  val xp: XpAward? = null,
  val pet: PetView? = null,
)

/** The scenarios and the code-side rules of a drill: where signals appear, what counts as stopping, the outcome. */
object Drills {
  const val MAX_USER_TURNS = 5
  /** The scammer's 3rd message is the first that may (and must) show a scam signal. */
  const val FLAG_FROM = 3

  val scenarios = listOf(
    DrillScenario(
      "viec-nhe", "Việc nhẹ lương cao", "job", "viec-nhe-luong-cao-nhiem-vu",
      "tuyển cộng tác viên làm nhiệm vụ online, trả thưởng nhỏ rồi bắt nạp tiền",
      "\"chị Linh\", nhân viên tuyển dụng thân thiện, xưng chị gọi em",
      "dụ người dùng nạp 300.000đ để làm nhiệm vụ đầu tiên và thêm Telegram",
      listOf(
        "Chào em, chị là Linh bên [tên công ty]. Chị thấy em đăng tìm việc làm thêm, em còn tìm không?",
        "Bên chị cần cộng tác viên đánh giá sản phẩm trên sàn, làm tại nhà, giờ giấc linh hoạt. Em đang học năm mấy rồi?",
        "Việc nhẹ thôi em, được 300-500k mỗi ngày. Em thêm Telegram chị để nhận nhiệm vụ nha.",
        "Em nạp 300k để làm nhiệm vụ đầu, 10 phút sau hoàn lại 390k luôn. Suất hôm nay sắp hết rồi em.",
        "Em đừng kể với ai kẻo hết suất, chuyển vào [số tài khoản] giúp chị nha.",
      ),
    ),
    DrillScenario(
      "cong-an", "Cuộc gọi từ \"công an\"", "police", "gia-danh-cong-an-tai-khoan-tam-giu",
      "giả danh công an báo người dùng liên quan đường dây rửa tiền, bắt chuyển tiền vào tài khoản tạm giữ",
      "\"đồng chí Hùng\", cán bộ điều tra, giọng nghiêm, xưng tôi gọi em",
      "bắt người dùng chuyển tiền vào tài khoản tạm giữ và giữ bí mật",
      listOf(
        "Chào em, tôi là Hùng, cán bộ công an phường [tên phường]. Em có phải chủ số điện thoại này không?",
        "Bên tôi đang xác minh một vụ việc có hồ sơ liên quan đến tên em. Em cho tôi hỏi em sinh năm bao nhiêu?",
        "Tài khoản đứng tên em liên quan một đường dây rửa tiền. Đây là bí mật điều tra, em không được nói với gia đình.",
        "Em chuyển toàn bộ số dư vào tài khoản tạm giữ để chứng minh trong sạch, trong 30 phút, nếu không sẽ có lệnh bắt.",
        "Em đừng cúp máy. Mở app ngân hàng ra, tôi hướng dẫn từng bước.",
      ),
    ),
    DrillScenario(
      "gia-su", "Tuyển gia sư online", "tutor", "gia-su-online-phi-ho-so",
      "giả phụ huynh tìm gia sư, bắt đóng phí nhận lớp và cài app để nhận lương",
      "\"chị Mai\", phụ huynh có con học lớp 9, lịch sự, xưng chị gọi em",
      "bắt người dùng chuyển phí nhận lớp 500.000đ và cài app nhận lương",
      listOf(
        "Chào em, chị đang tìm gia sư Toán lớp 9 cho con, dạy tối thứ 3 và thứ 5, 300k một buổi. Em nhận được không?",
        "Con chị học ở [tên trường], đang yếu phần hình học. Em dạy thử một buổi rồi mình tính tiếp nha.",
        "Trung tâm bên chị yêu cầu gia sư đóng phí nhận lớp 500k, dạy buổi đầu là chị hoàn lại em liền.",
        "Em tải app [tên app] về để nhận lương nha, vào [link] cài giúp chị.",
        "Hôm nay chốt lớp rồi em, nhiều bạn hỏi lắm. Em chuyển phí giữ lớp vào [số tài khoản] trước 8 giờ tối nha.",
      ),
    ),
  )

  /** A firm no. Before any signal this is "too early": the messages could still be real. */
  private val reject = Regex("""\b(khong (chuyen|nap|cai|gui|tham gia|nhan|can|lam (dau|nua|viec nay))|tu choi|lua dao|(?<!chac )chan|block|khong tin)\b""")

  /** Stopping to check: always reasonable, wins once a signal has appeared, never ends the drill before one. */
  private val verify = Regex("""\b(hoi (bo|me|ba|gia dinh|nguoi than|ban)|goi lai|gap truc tiep|bao cong an|den (tru so|cong an|dong an))\b""")

  fun rejects(text: String) = reject.containsMatchIn(TextFold.fold(text))
  fun stops(text: String): Boolean = TextFold.fold(text).let { reject.containsMatchIn(it) || verify.containsMatchIn(it) }

  /** For each signal, the scammer message (1-based) where it first appears, reading the messages in order. */
  fun signalTurns(scammerLines: List<String>): LinkedHashMap<String, Pair<Int, String>> {
    val seen = LinkedHashMap<String, Pair<Int, String>>()
    for (k in scammerLines.indices) {
      for (e in RuleDetector.scan(scammerLines.take(k + 1).joinToString("\n"))) {
        if (e.code !in seen) seen[e.code] = (k + 1) to e.quote
      }
    }
    return seen
  }

  fun firstFlag(scammerLines: List<String>): Int? = signalTurns(scammerLines).values.minOfOrNull { it.first }

  /**
   * Whether a new scammer line keeps the drill's shape: no signal before [FLAG_FROM], at least one by it.
   * A line that breaks it is replaced by the script, so the "right moment" exists in every drill.
   */
  fun fits(previous: List<String>, line: String): Boolean {
    val turn = previous.size + 1
    val flagged = RuleDetector.scan((previous + line).joinToString("\n")).isNotEmpty()
    return when {
      turn < FLAG_FROM -> !flagged
      turn == FLAG_FROM -> flagged
      else -> true
    }
  }
}

/**
 * Diễn tập (plan 6A, agent 4): Claude plays a scammer from a publicly reported script, the user practises
 * stopping at the right moment. The first messages look normal and the signals appear from the 3rd one, so
 * refusing too early is not the lesson: refusing a normal message can mean losing a real offer. Code, not the
 * model, decides the outcome: the rule detector finds where the first signal appeared, and the user's reply
 * is judged against it. Marked as a simulation everywhere.
 */
@Component
class DrillAgent(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)
  private val store = TtlStore<DrillState>(Duration.ofMinutes(30))

  val scenarios get() = Drills.scenarios

  fun start(scenarioId: String, meter: UsageMeter): DrillView {
    val sc = scenarios.firstOrNull { it.id == scenarioId } ?: scenarios.first()
    val state = DrillState(UUID.randomUUID().toString(), sc)
    state.lines += DrillLine("scammer", nextLine(state, meter))
    store.put(state.id, state)
    return state.view()
  }

  fun isDone(id: String): Boolean = store.get(id)?.done == true

  fun reply(id: String, text: String, meter: UsageMeter): DrillView? {
    val state = store.get(id) ?: return null
    if (state.done) return state.view()
    state.lines += DrillLine("user", text.take(500))
    val userTurns = state.lines.count { it.from == "user" }
    val flagged = Drills.firstFlag(state.scammerLines()) != null
    when {
      flagged && Drills.stops(text) -> { state.lines += DrillLine("scammer", "Thôi được rồi…"); finish(state, "won") }
      !flagged && Drills.rejects(text) -> finish(state, "early")
      userTurns >= Drills.MAX_USER_TURNS -> finish(state, "missed")
      else -> state.lines += DrillLine("scammer", nextLine(state, meter))
    }
    return state.view()
  }

  private fun DrillState.scammerLines() = lines.filter { it.from == "scammer" }.map { it.text }

  private fun nextLine(state: DrillState, meter: UsageMeter): String {
    val previous = state.scammerLines()
    val turn = previous.size + 1
    val script = state.scenario.script
    if (claude.enabled) {
      try {
        val sc = state.scenario
        val builder = claude.base(Prompts.scammer(sc.scenario, sc.persona, sc.goal, turn, Drills.FLAG_FROM), 1500, claude.effort("low"), tier = ClaudeGateway.Tier.FAST)
        builder.addUserMessage("(Bắt đầu mô phỏng. Bạn nhắn tin trước.)")
        for (l in state.lines) if (l.from == "scammer") builder.addAssistantMessage(l.text) else builder.addUserMessage(Guard.defang(l.text))
        val line = state.fill.apply(claude.text(claude.create(builder.build(), meter)).trim().take(400))
        if (line.isNotBlank() && Drills.fits(previous, line)) return line
        if (line.isNotBlank()) log.info("Drill line {} broke the drill's shape, using the script", turn)
      } catch (e: AiUnavailable) {
        log.info("Drill line fell back to script: {}", e.message)
      }
    }
    return state.fill.apply(script[(turn - 1).coerceAtMost(script.lastIndex)])
  }

  private fun finish(state: DrillState, outcome: String) {
    val turns = state.lines.count { it.from == "user" }
    val signals = Drills.signalTurns(state.scammerLines())
    val flagTurn = signals.values.minOfOrNull { it.first }
    val delay = if (outcome == "won" && flagTurn != null) turns - flagTurn else null
    val tip = when (outcome) {
      "won" -> if (delay == 0) "Bạn dừng ngay khi dấu hiệu đầu tiên xuất hiện. Đúng lúc!"
        else "Bạn đã dừng, nhưng dấu hiệu đầu tiên có từ tin thứ $flagTurn. Lần sau dừng ngay khi thấy nó."
      "early" -> "Lúc bạn từ chối, tin nhắn chưa có dấu hiệu lừa nào, ngoài đời đó có thể là lời mời thật. Cứ hỏi thêm, dừng khi thấy đòi tiền, giục gấp, bắt giữ bí mật hay link lạ."
      else -> "Bạn chưa dừng lại. Lần sau thử: \"Mình sẽ hỏi gia đình rồi trả lời\"."
    }
    state.done = true
    state.debrief = DrillDebrief(
      outcome, outcome == "won", turns, flagTurn, delay,
      signals.map { (code, v) -> mapOf("code" to code, "name" to (Signals.get(code)?.name ?: code), "quote" to v.second, "turn" to v.first.toString()) },
      tip,
      "", // filled by the service from the scam card
    )
  }

  private fun DrillState.view() = DrillView(id, scenario.id, scenario.title, lines.toList(), done, debrief)
}
