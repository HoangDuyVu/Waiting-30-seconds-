package app.dung30s.check

import app.dung30s.ai.CheckInput
import app.dung30s.auth.currentUserId
import app.dung30s.chat.ImageIn
import app.dung30s.common.ApiException
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.Executors

/** [images]: up to `app.chat.max-images` screenshots; [imageBase64] is the older one-image form. [sessionId]: the chat session. */
data class CheckRequest(
  val text: String = "",
  val images: List<ImageIn> = emptyList(),
  val imageBase64: String? = null,
  val imageType: String? = null,
  val sessionId: String? = null,
)

/** [answers]: question id -> picked option id; [typed]: question id -> an answer the user wrote in their own words. */
data class AnswersRequest(val answers: Map<String, String> = emptyMap(), val typed: Map<String, String> = emptyMap())

/** The test message the user sent and the other person's reply. */
data class ReactionRequest(val test: String = "", val reply: String)

@RestController
@RequestMapping("/api/checks")
class CheckController(private val service: CheckService) {
  private val log = LoggerFactory.getLogger(javaClass)
  private val pool = Executors.newVirtualThreadPerTaskExecutor()

  /**
   * Runs the investigation and streams it as server-sent events:
   * `step` for each tool the agent uses, then `ready` with the evidence and the probe questions,
   * or `error` (input, quota and session limits included).
   */
  @PostMapping(produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
  fun start(@RequestBody body: CheckRequest): SseEmitter {
    val userId = currentUserId()
    val images = (body.images + listOfNotNull(body.imageBase64?.let { ImageIn(it, body.imageType) }))
      .map { it.copy(data = it.data.substringAfter("base64,")) }.filter { it.data.isNotBlank() }
    val input = CheckInput(body.text.trim(), images)
    val emitter = SseEmitter(180_000L)
    // The client asked for an event stream, so input errors go out as an `error` event (a JSON error body would not be acceptable).
    try {
      service.validate(input)
    } catch (e: ApiException) {
      emitter.send(SseEmitter.event().name("error").data(mapOf("code" to e.code, "message" to e.message)))
      emitter.complete()
      return emitter
    }
    pool.submit {
      try {
        val start = service.start(userId, input, body.sessionId) { step -> emitter.send(SseEmitter.event().name("step").data(step)) }
        emitter.send(SseEmitter.event().name("ready").data(start))
        emitter.complete()
      } catch (e: ApiException) {
        runCatching { emitter.send(SseEmitter.event().name("error").data(mapOf("code" to e.code, "message" to e.message))) }
        emitter.complete()
      } catch (e: Exception) {
        log.warn("Check failed: {}", e.toString())
        runCatching { emitter.send(SseEmitter.event().name("error").data(mapOf("code" to "error", "message" to "Tofu gặp lỗi, thử lại nhé"))) }
        emitter.complete()
      }
    }
    return emitter
  }

  @PostMapping("/{id}/answers")
  fun answer(@PathVariable id: String, @RequestBody body: AnswersRequest) = service.answer(currentUserId(), id, body.answers, body.typed)

  @PostMapping("/{id}/reaction")
  fun reaction(@PathVariable id: String, @RequestBody body: ReactionRequest) = service.react(currentUserId(), id, body.test, body.reply)

  @GetMapping("/{id}")
  fun result(@PathVariable id: String) = service.result(currentUserId(), id)
}
