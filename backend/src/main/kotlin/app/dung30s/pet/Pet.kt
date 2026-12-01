package app.dung30s.pet

import app.dung30s.auth.currentUserId
import app.dung30s.knowledge.ScamCard
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.learn.GuideLibrary
import app.dung30s.learn.LessonProgressRepository
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Entity
@Table(name = "xp_events")
class XpEvent(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID,
  val source: String,
  val xp: Int,
  val doubled: Boolean,
  @Column(name = "xp_date") val date: LocalDate,
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

interface XpEventRepository : JpaRepository<XpEvent, UUID> {
  fun findByUserId(userId: UUID): List<XpEvent>
  fun existsByUserIdAndSource(userId: UUID, source: String): Boolean
  fun findByUserIdAndSource(userId: UUID, source: String): List<XpEvent>
  fun deleteByUserId(userId: UUID)
}

/** A growth stage of the user's Tofu, from kitten to guardian. */
data class Stage(val index: Int, val name: String, val minXp: Int)

/** Something Tofu says in the bubble over its head; `kind`/`id` say what tapping it opens. */
data class Bubble(val text: String, val kind: String, val id: String? = null)

data class TodayLesson(val lessonId: String, val title: String, val icon: String, val done: Boolean)

data class PetView(
  val xp: Int,
  val stage: Int,
  val stageName: String,
  val stageMinXp: Int,
  val nextStageName: String?,
  val nextStageXp: Int?,
  val todayXp: Int,
  val streak: Int,
  val today: TodayLesson?,
  val bubbles: List<Bubble>,
)

data class XpAward(val gained: Int, val doubled: Boolean, val grewTo: String?)

/**
 * The Tofu pet: experience points from quizzes, checks and drills, growth stages, "bài hôm nay" (double points),
 * and the reminder lines shown in Tofu's speech bubble. All computed by code from the user's own data.
 */
@Service
class PetService(
  private val events: XpEventRepository,
  private val cards: ScamCardRepository,
  private val guides: GuideLibrary,
  private val progress: LessonProgressRepository,
) {
  companion object {
    val STAGES = listOf(
      Stage(0, "Mèo con", 0),
      Stage(1, "Mèo nhỡ", 100),
      Stage(2, "Mèo lớn", 300),
      Stage(3, "Mèo canh gác", 600),
      Stage(4, "Hộ vệ Tofu", 1000),
    )
    const val XP_PER_RIGHT = 10
    const val XP_PER_CHECK = 5
    private val VN = ZoneId.of("Asia/Ho_Chi_Minh")

    fun stageFor(xp: Int): Stage = STAGES.last { xp >= it.minXp }

    /**
     * Drill points by timing against the first scam signal: stopping right at it 30, one reply later 20, then 10.
     * Refusing before any signal ("early") or never stopping ("missed") still earns 5 for practising.
     */
    fun drillXp(outcome: String, delay: Int?): Int =
      if (outcome == "won") (30 - 10 * (delay ?: 0).coerceAtLeast(0)).coerceAtLeast(10) else 5
  }

  fun today(): LocalDate = LocalDate.now(VN)

  /** The same scam card for everyone on a given day, rotating through the published cards. */
  fun todayCard(date: LocalDate = today()): ScamCard? {
    val all = cards.findByStatus("PUBLISHED").sortedBy { it.id }
    if (all.isEmpty()) return null
    return all[Math.floorMod(date.toEpochDay(), all.size.toLong()).toInt()]
  }

  /**
   * Quiz points: 10 per right answer, counted only above the previous best, so retrying never farms points
   * but improving does. Doubled when the lesson is today's lesson.
   */
  @Transactional
  fun awardQuiz(userId: UUID, lessonId: String, previousBest: Int?, correct: Int): XpAward {
    val base = (correct - (previousBest ?: 0)).coerceAtLeast(0) * XP_PER_RIGHT
    val doubled = base > 0 && todayCard()?.id == lessonId
    return add(userId, "lesson:$lessonId", if (doubled) base * 2 else base, doubled)
  }

  /** A finished message check feeds Tofu a little. Once per check. */
  @Transactional
  fun awardCheck(userId: UUID, checkId: String): XpAward {
    val source = "check:$checkId"
    if (events.existsByUserIdAndSource(userId, source)) return XpAward(0, false, null)
    return add(userId, source, XP_PER_CHECK, false)
  }

  /**
   * Drill points from the result ([drillXp]). Like quizzes, only the part above the best result already earned for that scenario counts, so replaying a
   * drill never farms points but doing it better does.
   */
  @Transactional
  fun awardDrill(userId: UUID, scenarioId: String, outcome: String, delay: Int?): XpAward {
    val source = "drill:$scenarioId"
    val earned = events.findByUserIdAndSource(userId, source).sumOf { it.xp }
    return add(userId, source, (drillXp(outcome, delay) - earned).coerceAtLeast(0), false)
  }

  private fun add(userId: UUID, source: String, xp: Int, doubled: Boolean): XpAward {
    if (xp <= 0) return XpAward(0, false, null)
    val before = total(userId)
    events.save(XpEvent(userId = userId, source = source, xp = xp, doubled = doubled, date = today()))
    val after = stageFor(before + xp)
    return XpAward(xp, doubled, after.name.takeIf { after.index > stageFor(before).index })
  }

  private fun total(userId: UUID) = events.findByUserId(userId).sumOf { it.xp }

  fun view(userId: UUID): PetView {
    val ev = events.findByUserId(userId)
    val xp = ev.sumOf { it.xp }
    val stage = stageFor(xp)
    val next = STAGES.getOrNull(stage.index + 1)
    val day = today()
    val todayXp = ev.filter { it.date == day }.sumOf { it.xp }
    val days = ev.map { it.date }.toSet()
    // Streak: consecutive days with points, ending today (or yesterday, so it is not lost before today's visit).
    var d = if (day in days) day else day.minusDays(1)
    var streak = 0
    while (d in days) { streak++; d = d.minusDays(1) }

    val prog = progress.findByUserId(userId).associateBy { it.lessonId }
    val card = todayCard(day)
    val today = card?.let { TodayLesson(it.id, it.title, it.icon, prog[it.id]?.bestScore != null) }

    val bubbles = buildList {
      if (today != null && !today.done) add(Bubble("Bài hôm nay x2 KN: ${today.title}", "card", today.lessonId))
      cards.findByStatus("PUBLISHED").filter { it.hot && prog[it.id]?.readAt == null && it.id != today?.lessonId }
        .maxByOrNull { it.createdAt }?.let { add(Bubble("Chiêu mới nè: ${it.title}", "card", it.id)) }
      guides.all.firstOrNull { prog[it.id]?.bestScore == null }?.let { add(Bubble("Lỡ bị lừa thì sao? Đọc \"${it.title}\"", "guide", it.id)) }
      if (next != null && next.minXp - xp <= 50) add(Bubble("Còn ${next.minXp - xp} KN nữa là mình thành ${next.name}!", "none"))
      if (streak >= 2) add(Bubble("Chuỗi $streak ngày rồi, giữ lửa nhé!", "none"))
      if (todayXp == 0) add(Bubble("Có tin nhắn nào lạ không? Gửi mình xem với", "check"))
      if (isEmpty()) add(Bubble("Nhớ nha: người lạ + tiền + gấp = dừng 30 giây", "check"))
    }
    return PetView(xp, stage.index, stage.name, stage.minXp, next?.name, next?.minXp, todayXp, streak, today, bubbles)
  }

  @Transactional
  fun deleteFor(userId: UUID) = events.deleteByUserId(userId)
}

@RestController
@RequestMapping("/api/pet")
class PetController(private val pets: PetService) {
  @GetMapping
  fun pet(): PetView = pets.view(currentUserId())
}
