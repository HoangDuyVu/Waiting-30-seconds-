package app.dung30s.learn

import app.dung30s.ai.QuizAgent
import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.common.Json
import app.dung30s.common.NotFound
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.pet.PetService
import app.dung30s.pet.PetView
import app.dung30s.pet.XpAward
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lessons are scam cards (the "Chiêu mới" feed) and the after-scam guides. Each has a 5-question quiz:
 * guides carry their own; a card's quiz is made once by [QuizAgent], stored, and shared by every user.
 */
@Service
class LearnService(
  private val guides: GuideLibrary,
  private val cards: ScamCardRepository,
  private val quizzes: QuizRepository,
  private val progress: LessonProgressRepository,
  private val agent: QuizAgent,
  private val usage: UsageService,
  private val pets: PetService,
) {
  private val locks = ConcurrentHashMap<String, Any>()

  fun quiz(lessonId: String, userId: UUID): Quiz {
    guides.get(lessonId)?.let { return Quiz(it.id, it.quiz, "team") }
    val card = cards.findById(lessonId).filter { it.status == "PUBLISHED" }.orElseThrow { NotFound("Không có bài này") }
    quizzes.findById(lessonId).orElse(null)?.let { return Quiz(lessonId, Quizzes.read(it.questionsJson), it.madeBy) }
    // One maker per card at a time; a second reader waits and then gets the stored quiz.
    synchronized(locks.computeIfAbsent(lessonId) { Any() }) {
      quizzes.findById(lessonId).orElse(null)?.let { return Quiz(lessonId, Quizzes.read(it.questionsJson), it.madeBy) }
      val meter = UsageMeter()
      val (questions, madeBy) = agent.make(card, cards.findByStatus("PUBLISHED"), meter)
      quizzes.save(QuizRow(lessonId, Json.write(questions), madeBy))
      // Tokens go on the ledger of the user who opened it first, but it does not use up one of their checks.
      if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)
      return Quiz(lessonId, questions, madeBy)
    }
  }

  /** Drops a stored quiz so it is made again (after a card is edited). */
  fun forget(lessonId: String) {
    if (quizzes.existsById(lessonId)) quizzes.deleteById(lessonId)
  }

  @Transactional
  fun markRead(userId: UUID, lessonId: String): ProgressView {
    requireLesson(lessonId)
    val row = row(userId, lessonId)
    if (row.readAt == null) row.readAt = Instant.now()
    row.updatedAt = Instant.now()
    return progress.save(row).view()
  }

  /**
   * Grades the answers on the server (the client only sends what was picked), saves the best score and
   * awards Tofu's experience points.
   */
  @Transactional
  fun submit(userId: UUID, lessonId: String, answers: List<Int>): ScoreResult {
    val quiz = quiz(lessonId, userId)
    if (answers.size != quiz.questions.size) throw BadInput("Cần trả lời đủ ${quiz.questions.size} câu")
    val correct = quiz.questions.zip(answers).count { (q, a) -> q.answer == a }
    val row = row(userId, lessonId)
    val previous = row.bestScore
    if (row.readAt == null) row.readAt = Instant.now()
    row.bestScore = maxOf(previous ?: 0, correct)
    row.attempts += 1
    row.updatedAt = Instant.now()
    val saved = progress.save(row).view()
    val award = pets.awardQuiz(userId, lessonId, previous, correct)
    return ScoreResult(correct, saved, award, pets.view(userId))
  }

  fun progressOf(userId: UUID): Map<String, ProgressView> = progress.findByUserId(userId).associate { it.lessonId to it.view() }

  @Transactional
  fun deleteFor(userId: UUID) = progress.deleteByUserId(userId)

  private fun requireLesson(id: String) {
    if (guides.get(id) == null && !cards.existsById(id)) throw NotFound("Không có bài này")
  }

  private fun row(userId: UUID, lessonId: String) = progress.findByUserIdAndLessonId(userId, lessonId) ?: LessonProgress(userId = userId, lessonId = lessonId)

  private fun LessonProgress.view() = ProgressView(readAt != null, bestScore, Quizzes.SIZE, attempts)
}

/** Rule-made quizzes are cheap and deterministic: drop them at startup so changes to [app.dung30s.ai.RuleQuiz] show up. Claude-made ones stay. */
@Component
class RuleQuizReset(private val quizzes: QuizRepository) : ApplicationRunner {
  override fun run(args: ApplicationArguments) {
    quizzes.deleteByMadeBy("rules")
  }
}

data class ScoreRequest(val answers: List<Int>)

data class ScoreResult(val correct: Int, val progress: ProgressView, val xp: XpAward, val pet: PetView)

@RestController
@RequestMapping("/api")
class LearnController(private val service: LearnService, private val guides: GuideLibrary) {
  /** The "Lỡ bị lừa" guides for the home screen. */
  @GetMapping("/guides")
  fun guides(): List<GuideView> = guides.all.map { it.view() }

  @GetMapping("/guides/{id}")
  fun guide(@PathVariable id: String): GuideView = guides.get(id)?.view() ?: throw NotFound("Không có bài này")

  @GetMapping("/lessons/{id}/quiz")
  fun quiz(@PathVariable id: String): Quiz = service.quiz(id, currentUserId())

  @PostMapping("/lessons/{id}/read")
  fun read(@PathVariable id: String): ProgressView = service.markRead(currentUserId(), id)

  @PostMapping("/lessons/{id}/score")
  fun score(@PathVariable id: String, @RequestBody body: ScoreRequest): ScoreResult = service.submit(currentUserId(), id, body.answers)

  @GetMapping("/lessons/progress")
  fun progress(): Map<String, ProgressView> = service.progressOf(currentUserId())
}
