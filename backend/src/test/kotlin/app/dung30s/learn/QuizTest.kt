package app.dung30s.learn

import app.dung30s.ai.QuizAgent
import app.dung30s.ai.RuleQuiz
import app.dung30s.common.Json
import app.dung30s.knowledge.CardSeed
import app.dung30s.knowledge.ScamCard
import app.dung30s.knowledge.toEntity
import app.dung30s.risk.QuoteVerifier
import org.springframework.core.io.ClassPathResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The rule-based quiz maker and the team guides, over the real seed data. */
class QuizTest {
  private val cards: List<ScamCard> = ClassPathResource("data/cards.json").inputStream.use {
    Json.mapper.readValue<List<CardSeed>>(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, CardSeed::class.java))
  }.map { it.toEntity() }

  private fun assertWellFormed(where: String, qs: List<QuizQuestion>) {
    assertEquals(Quizzes.SIZE, qs.size, "$where: question count")
    assertEquals(qs.size, qs.map { it.q }.toSet().size, "$where: repeated question")
    for (q in qs) {
      assertEquals(4, q.options.size, "$where: ${q.q}")
      assertEquals(4, q.options.map { it.lowercase() }.toSet().size, "$where: repeated option in ${q.q}: ${q.options}")
      assertTrue(q.answer in 0..3, "$where: answer index")
      assertTrue(q.why.isNotBlank(), "$where: explanation")
    }
  }

  @Test fun `every card gets five well-formed questions`() {
    for (card in cards) assertWellFormed(card.id, Quizzes.shuffle(card.id, RuleQuiz.forCard(card, cards)))
  }

  @Test fun `card-specific right answers come from the card text`() {
    for (card in cards) {
      val lesson = QuizAgent.lessonText(card)
      for (q in RuleQuiz.forCard(card, cards).filter { it.evidence != null }) {
        assertTrue(QuoteVerifier.appearsIn(q.evidence!!, lesson), "${card.id}: evidence not in card: ${q.evidence}")
        assertTrue(QuoteVerifier.appearsIn(q.options[q.answer], lesson), "${card.id}: right answer not in card: ${q.options[q.answer]}")
      }
    }
  }

  @Test fun `most questions are about the card itself`() {
    val specific = cards.map { c -> RuleQuiz.forCard(c, cards).count { it.evidence != null } }
    assertTrue(specific.all { it >= 3 }, specific.toString())
  }

  @Test fun `shuffle is stable and moves the right answer around`() {
    val card = cards.first()
    val a = Quizzes.shuffle(card.id, RuleQuiz.forCard(card, cards))
    assertEquals(a, Quizzes.shuffle(card.id, RuleQuiz.forCard(card, cards)))
    val positions = cards.flatMap { c -> Quizzes.shuffle(c.id, RuleQuiz.forCard(c, cards)).map { it.answer } }
    assertTrue(positions.toSet().size == 4, "right answer always at ${positions.toSet()}")
    for (q in a) assertTrue(q.options[q.answer].isNotBlank())
  }

  @Test fun `team guides load with valid quizzes`() {
    val guides = GuideLibrary().all
    assertTrue(guides.size >= 4)
    for (g in guides) assertWellFormed(g.id, g.quiz)
  }
}
