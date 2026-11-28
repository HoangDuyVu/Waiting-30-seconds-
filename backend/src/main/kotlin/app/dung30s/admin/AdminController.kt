package app.dung30s.admin

import app.dung30s.ai.CardCuratorAgent
import app.dung30s.auth.currentUserId
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DraftRequest(val text: String? = null, val url: String? = null)

/** Team-only: the card-curator agent drafts, a person publishes. */
@RestController
@RequestMapping("/api/admin/cards")
class AdminController(private val curator: CardCuratorAgent, private val usage: UsageService) {
  @GetMapping("/drafts")
  fun drafts() = curator.drafts()

  @PostMapping("/draft")
  fun draft(@RequestBody body: DraftRequest): CardCuratorAgent.DraftResult {
    val meter = UsageMeter()
    val result = curator.draft(body.text, body.url, meter)
    usage.record(currentUserId(), meter, countAction = false)
    return result
  }

  @PostMapping("/{id}/publish")
  fun publish(@PathVariable id: String) = curator.publish(id).view()
}
