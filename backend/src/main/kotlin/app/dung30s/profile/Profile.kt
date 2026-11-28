package app.dung30s.profile

import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.common.Json
import app.dung30s.knowledge.CardRetriever
import app.dung30s.knowledge.CardView
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "profiles")
class Profile(
  @Id @Column(name = "user_id") val userId: UUID,
  @Column(name = "answers_json") var answersJson: String,
  var score: Double,
  @Column(name = "risk_level") var level: Int,
  @Column(name = "updated_at") var updatedAt: Instant = Instant.now(),
)

interface ProfileRepository : JpaRepository<Profile, UUID>

data class OnboardingOption(val label: String, val icon: String?, val weight: Double)

/** `more`: extra answers shown after picking the last option (e.g. all provinces behind "Tỉnh khác"); they carry no weight. */
data class OnboardingQuestion(
  val key: String,
  val text: String,
  val hint: String,
  val multi: Boolean,
  val options: List<OnboardingOption>,
  val more: List<String> = emptyList(),
)

/** The 34 provincial-level units since 1/7/2025, minus the three shown as buttons. */
private val OTHER_PROVINCES = listOf(
  "An Giang", "Bắc Ninh", "Cà Mau", "Cao Bằng", "Cần Thơ", "Đắk Lắk", "Điện Biên", "Đồng Nai", "Đồng Tháp", "Gia Lai",
  "Hà Tĩnh", "Hải Phòng", "Huế", "Hưng Yên", "Khánh Hòa", "Lai Châu", "Lâm Đồng", "Lạng Sơn", "Lào Cai", "Nghệ An",
  "Ninh Bình", "Phú Thọ", "Quảng Ngãi", "Quảng Ninh", "Quảng Trị", "Sơn La", "Tây Ninh", "Thái Nguyên", "Thanh Hóa",
  "Tuyên Quang", "Vĩnh Long",
)

data class Assessment(
  val answers: Map<String, List<String>>,
  val score: Double,
  val level: Int,
  val levelLabel: String,
  val reasons: List<String>,
  val tags: List<String>,
  val topScams: List<CardView>,
)

/**
 * The 5 onboarding questions and the "mức dễ bị nhắm" assessment.
 * The score is added up in code from fixed weights (draft: to be tuned with the student survey);
 * the 3 likely scams come from the card retriever, ranked by who each card targets.
 */
@Service
class ProfileService(private val repo: ProfileRepository, private val retriever: CardRetriever) {
  val questions = listOf(
    OnboardingQuestion("role", "Bạn đang là?", "5 câu thôi, để Tofu hiểu bạn.", false, listOf(
      OnboardingOption("Học sinh", "tutor", 2.0), OnboardingOption("Sinh viên", "tutor", 2.0), OnboardingOption("Đi làm", "job", 1.0),
      OnboardingOption("Tự kinh doanh", "store", 2.0), OnboardingOption("Nghỉ hưu", "family", 2.0),
    )),
    OnboardingQuestion("city", "Bạn sống ở đâu?", "Để báo chiêu đang nổi gần bạn.", false, listOf(
      OnboardingOption("TP.HCM", "pin", 0.0), OnboardingOption("Hà Nội", "pin", 0.0), OnboardingOption("Đà Nẵng", "pin", 0.0), OnboardingOption("Tỉnh khác", "pin", 0.0),
    ), more = OTHER_PROVINCES),
    OnboardingQuestion("apps", "Bạn hay nhắn tin qua đâu?", "Chọn nhiều cũng được.", true, listOf(
      OnboardingOption("Zalo", "chat", 0.5), OnboardingOption("Messenger", "chat", 0.5), OnboardingOption("Telegram", "bot", 1.0),
      OnboardingOption("TikTok", "chat", 0.5), OnboardingOption("SMS", "chat", 0.5),
    )),
    OnboardingQuestion("past", "Bạn từng gặp lừa đảo chưa?", "Không ai trách bạn đâu.", false, listOf(
      OnboardingOption("Chưa từng", null, 0.0), OnboardingOption("Suýt bị lừa", null, 2.0), OnboardingOption("Đã bị lừa", null, 2.0), OnboardingOption("Người quen bị", null, 1.0),
    )),
    OnboardingQuestion("want", "Bạn đang quan tâm gì?", "Chọn nhiều cũng được.", true, listOf(
      OnboardingOption("Việc làm thêm", "job", 2.0), OnboardingOption("Vay tiền", "loan", 2.0), OnboardingOption("Đầu tư", "chart", 2.0),
      OnboardingOption("Mua bán online", "bag", 1.0), OnboardingOption("Hẹn hò", "heart", 2.0),
    )),
  )

  @Transactional
  fun save(userId: UUID, answers: Map<String, List<String>>): Assessment {
    val clean = clean(answers)
    val a = assess(clean)
    val row = repo.findById(userId).orElse(null) ?: Profile(userId, "", 0.0, 1)
    row.answersJson = Json.write(clean)
    row.score = a.score
    row.level = a.level
    row.updatedAt = Instant.now()
    repo.save(row)
    return a
  }

  fun get(userId: UUID): Assessment? = repo.findById(userId).orElse(null)?.let { assess(Json.read(it.answersJson)) }

  fun answers(userId: UUID): Map<String, List<String>> = repo.findById(userId).orElse(null)?.let { Json.read<Map<String, List<String>>>(it.answersJson) }.orEmpty()

  fun tagsOf(userId: UUID): List<String> = answers(userId).values.flatten()

  /** A one-line summary for the agents' context, e.g. "Sinh viên, TP.HCM, dùng Zalo, Telegram; quan tâm Việc làm thêm". */
  fun contextLine(userId: UUID): String? {
    val a = answers(userId)
    if (a.isEmpty()) return null
    return buildList {
      a["role"]?.firstOrNull()?.let(::add)
      a["city"]?.firstOrNull()?.let(::add)
      a["apps"]?.takeIf { it.isNotEmpty() }?.let { add("dùng " + it.joinToString()) }
      a["past"]?.firstOrNull()?.let { add("trải nghiệm: $it") }
      a["want"]?.takeIf { it.isNotEmpty() }?.let { add("quan tâm " + it.joinToString()) }
    }.joinToString("; ")
  }

  @Transactional
  fun delete(userId: UUID) {
    if (repo.existsById(userId)) repo.deleteById(userId)
  }

  private fun clean(answers: Map<String, List<String>>): Map<String, List<String>> = questions.associate { q ->
    val allowed = q.options.map { it.label }.toSet() + q.more
    val picked = answers[q.key].orEmpty().filter { it in allowed }.distinct()
    if (!q.multi && picked.size > 1) throw BadInput("Câu \"${q.text}\" chỉ chọn một")
    q.key to picked
  }.filterValues { it.isNotEmpty() }

  fun assess(answers: Map<String, List<String>>): Assessment {
    val factors = mutableListOf<Pair<Double, String>>()
    var score = 0.0
    for (q in questions) for (label in answers[q.key].orEmpty()) {
      val w = q.options.firstOrNull { it.label == label }?.weight ?: 0.0
      score += w
      if (w >= 1.0) factors += w to label
    }
    score = minOf(10.0, Math.round(score * 10) / 10.0)
    val level = when {
      score >= 7 -> 3
      score >= 4 -> 2
      else -> 1
    }
    val tags = answers.values.flatten()
    val reasons = factors.sortedByDescending { it.first }.take(2).map { it.second }
    val top = retriever.forProfile(tags, 3).map { it.card.view(it.score) }
    return Assessment(answers, score, level, mapOf(3 to "Cao", 2 to "Trung bình", 1 to "Thấp").getValue(level), reasons, tags, top)
  }
}

data class ProfileRequest(val answers: Map<String, List<String>>)

@RestController
@RequestMapping("/api/profile")
class ProfileController(private val service: ProfileService) {
  @GetMapping("/questions")
  fun questions() = service.questions

  @GetMapping
  fun mine() = service.get(currentUserId())

  @PostMapping
  fun save(@RequestBody body: ProfileRequest) = service.save(currentUserId(), body.answers)
}
