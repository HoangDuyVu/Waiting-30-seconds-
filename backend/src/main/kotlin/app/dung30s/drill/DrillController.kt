package app.dung30s.drill

import app.dung30s.security.InputGuard
import app.dung30s.ai.DrillAgent
import app.dung30s.ai.DrillView
import app.dung30s.auth.currentUserId
import app.dung30s.common.NotFound
import app.dung30s.knowledge.ScamCardRepository
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DrillStartRequest(val scenarioId: String)

data class DrillReplyRequest(val text: String)

@RestController
@RequestMapping("/api/drills")
class DrillController(
  private val agent: DrillAgent,
  private val usage: UsageService,
  private val cards: ScamCardRepository,
  private val guard: InputGuard,
  private val chats: app.dung30s.chat.ChatSessions,
  private val pets: app.dung30s.pet.PetService,
) {
  @GetMapping("/scenarios")
  fun scenarios() = agent.scenarios.map {
    mapOf("id" to it.id, "title" to it.title, "icon" to it.icon, "channel" to it.channel, "caller" to it.caller, "callerLabel" to it.callerLabel, "voice" to it.voice)
  }

  @PostMapping
  fun start(@RequestBody body: DrillStartRequest): DrillView {
    val userId = currentUserId()
    usage.ensureQuota(userId)
    val meter = UsageMeter()
    val view = agent.start(body.scenarioId, meter)
    usage.record(userId, meter)
    return view
  }

  @PostMapping("/{id}/reply")
  fun reply(@PathVariable id: String, @RequestBody body: DrillReplyRequest): DrillView {
    val userId = currentUserId()
    chats.checkMessage(body.text)
    guard.enforce(userId, "drill", body.text)
    val meter = UsageMeter()
    val wasDone = agent.isDone(id)
    val view = agent.reply(id, body.text, meter) ?: throw NotFound("Bài diễn tập đã hết hạn")
    if (meter.calls.get() > 0) usage.record(userId, meter, countAction = false)
    return withResult(userId, view, wasDone)
  }

  /** A phone-call drill: the user pressed the red button. Judged like a refusal at this point of the call. */
  @PostMapping("/{id}/hangup")
  fun hangUp(@PathVariable id: String): DrillView {
    val userId = currentUserId()
    val wasDone = agent.isDone(id)
    val view = agent.hangUp(id) ?: throw NotFound("Bài diễn tập đã hết hạn")
    return withResult(userId, view, wasDone)
  }

  /** Adds the scam card's verify step to a finished drill, and Tofu's points once, on the turn that ended it. */
  private fun withResult(userId: java.util.UUID, view: DrillView, wasDone: Boolean): DrillView {
    val scenario = agent.scenarios.first { it.id == view.scenarioId }
    val d = view.debrief ?: return view
    val withVerify = view.copy(debrief = d.copy(verify = cards.findById(scenario.cardId).map { it.verify }.orElse("")))
    // Points once, on the reply that ended the drill.
    if (wasDone) return withVerify
    val xp = pets.awardDrill(userId, scenario.id, d.outcome, d.delay)
    return withVerify.copy(xp = xp, pet = pets.view(userId))
  }
}
