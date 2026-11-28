package app.dung30s.learn

import app.dung30s.common.Json
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID
import kotlin.random.Random

/** One multiple-choice question. `answer` is the index of the right option; `evidence` is the lesson text it rests on. */
data class QuizQuestion(val q: String, val options: List<String>, val answer: Int, val why: String, val evidence: String? = null)

/** `madeBy`: "team" (written by people), "ai" (Claude, checked against the lesson), "rules" (built from the card's fields). */
data class Quiz(val lessonId: String, val questions: List<QuizQuestion>, val madeBy: String)

data class GuideSection(val title: String, val points: List<String>)

data class Guide(
  val id: String,
  val title: String,
  val icon: String,
  val minutes: Int,
  val summary: String,
  val sections: List<GuideSection>,
  val quiz: List<QuizQuestion>,
) {
  fun view() = GuideView(id, title, icon, minutes, summary, sections)
}

data class GuideView(val id: String, val title: String, val icon: String, val minutes: Int, val summary: String, val sections: List<GuideSection>)

data class ProgressView(val read: Boolean, val best: Int?, val total: Int, val attempts: Int)

@Entity
@Table(name = "quizzes")
class QuizRow(
  @Id @Column(name = "lesson_id") val lessonId: String,
  @Column(name = "questions_json") var questionsJson: String,
  @Column(name = "made_by") var madeBy: String,
  @Column(name = "created_at") var createdAt: Instant = Instant.now(),
)

interface QuizRepository : JpaRepository<QuizRow, String> {
  @org.springframework.transaction.annotation.Transactional
  fun deleteByMadeBy(madeBy: String): Long
}

@Entity
@Table(name = "lesson_progress")
class LessonProgress(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID,
  @Column(name = "lesson_id") val lessonId: String,
  @Column(name = "read_at") var readAt: Instant? = null,
  @Column(name = "best_score") var bestScore: Int? = null,
  var attempts: Int = 0,
  @Column(name = "updated_at") var updatedAt: Instant = Instant.now(),
)

interface LessonProgressRepository : JpaRepository<LessonProgress, UUID> {
  fun findByUserId(userId: UUID): List<LessonProgress>
  fun findByUserIdAndLessonId(userId: UUID, lessonId: String): LessonProgress?
  fun deleteByUserId(userId: UUID)
}

object Quizzes {
  const val SIZE = 5

  /**
   * Shuffles the options of every question, the same way every time for a lesson (so a reload shows the
   * same quiz). Models and writers tend to put the right answer first; this spreads it out.
   */
  fun shuffle(lessonId: String, questions: List<QuizQuestion>): List<QuizQuestion> = questions.mapIndexed { i, q ->
    val order = q.options.indices.shuffled(Random("$lessonId#$i".hashCode()))
    QuizQuestion(q.q, order.map { q.options[it] }, order.indexOf(q.answer), q.why, q.evidence)
  }

  fun read(text: String): List<QuizQuestion> = Json.mapper.readValue(text, Json.mapper.typeFactory.constructCollectionType(List::class.java, QuizQuestion::class.java))
}

/** The "what to do after being scammed" guides, written by the team with their quizzes (data/guides.json). */
@Component
class GuideLibrary {
  private val log = LoggerFactory.getLogger(javaClass)

  val all: List<Guide> = ClassPathResource("data/guides.json").inputStream.use {
    Json.mapper.readValue<List<Guide>>(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, Guide::class.java))
  }.map { g ->
    require(g.quiz.size == Quizzes.SIZE && g.quiz.all { q -> q.options.size == 4 && q.answer in 0..3 }) { "Guide ${g.id}: quiz must have 5 questions with 4 options" }
    g.copy(quiz = Quizzes.shuffle(g.id, g.quiz))
  }.also { log.info("Guides: {} loaded", it.size) }

  private val byId = all.associateBy { it.id }

  fun get(id: String): Guide? = byId[id]
}
