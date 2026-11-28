package app.dung30s.check

import app.dung30s.ai.CheckInput
import app.dung30s.auth.currentUserId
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

data class CheckRequest(val text: String = "", val imageBase64: String? = null, val imageType: String? = null)

data class AnswersRequest(val answers: Map<String, String> = emptyMap())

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
   * or `error`. Input and quota errors are plain HTTP errors before the stream starts.
   */
  @PostMapping(produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
  fun start(@RequestBody body: CheckRequest): SseEmitter {
    val userId = currentUserId()
    val input = CheckInput(body.text.trim(), body.imageBase64?.substringAfter("base64,"), body.imageType)
    service.validate(input)
    val emitter = SseEmitter(180_000L)
    pool.submit {
      try {
        val start = service.start(userId, input) { step -> emitter.send(SseEmitter.event().name("step").data(step)) }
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
  fun answer(@PathVariable id: String, @RequestBody body: AnswersRequest) = service.answer(currentUserId(), id, body.answers)

  @PostMapping("/{id}/reaction")
  fun reaction(@PathVariable id: String, @RequestBody body: ReactionRequest) = service.react(currentUserId(), id, body.test, body.reply)

  @GetMapping("/{id}")
  fun result(@PathVariable id: String) = service.result(currentUserId(), id)
}
