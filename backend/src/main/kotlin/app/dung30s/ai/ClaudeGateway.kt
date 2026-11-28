package app.dung30s.ai

import app.dung30s.config.AppProperties
import app.dung30s.usage.UsageMeter
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.RateLimitException
import com.anthropic.models.messages.CacheControlEphemeral
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Duration

/** Thrown when the model path cannot finish; callers fall back to the rule-based path. */
class AiUnavailable(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * The one place that talks to Claude.
 * - `app.ai.provider`: `anthropic`, `mock`, or `auto` (Claude when an API key is set).
 * - Every call is metered into the [UsageMeter] of the user action it serves.
 * - The system prompt is sent as a cached block: it and the tool list are the same on every call.
 * - A refusal or an API failure raises [AiUnavailable]; every agent has a rule-based fallback, so the
 *   user still gets a result and the level is still computed by code.
 */
@Component
class ClaudeGateway(private val props: AppProperties) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val bedrock = props.ai.provider.equals("bedrock", ignoreCase = true)

  val enabled: Boolean = when (props.ai.provider.lowercase()) {
    "anthropic", "bedrock" -> true
    "mock" -> false
    else -> props.ai.apiKey.isNotBlank() || !System.getenv("ANTHROPIC_API_KEY").isNullOrBlank()
  }

  /** Bedrock model ids carry an "anthropic." prefix. */
  val model: String = if (bedrock && !props.ai.model.startsWith("anthropic.")) "anthropic." + props.ai.model else props.ai.model

  private val client: AnthropicClient by lazy {
    if (bedrock) {
      // AWS_REGION plus the default AWS credential chain (an EC2/App Runner instance role in production).
      AnthropicOkHttpClient.builder().backend(com.anthropic.bedrock.backends.BedrockMantleBackend.fromEnv()).timeout(Duration.ofSeconds(90)).maxRetries(2).build()
    } else {
      val b = AnthropicOkHttpClient.builder().fromEnv().timeout(Duration.ofSeconds(90)).maxRetries(2)
      if (props.ai.apiKey.isNotBlank()) b.apiKey(props.ai.apiKey)
      b.build()
    }
  }

  init {
    LoggerFactory.getLogger(javaClass).info("AI provider: {} (model {})", if (!enabled) "rule-based fallback" else if (bedrock) "bedrock" else "anthropic", model)
  }

  fun effort(level: String = props.ai.effort): OutputConfig.Effort = when (level.lowercase()) {
    "low" -> OutputConfig.Effort.LOW
    "high" -> OutputConfig.Effort.HIGH
    "xhigh" -> OutputConfig.Effort.XHIGH
    "max" -> OutputConfig.Effort.MAX
    else -> OutputConfig.Effort.MEDIUM
  }

  /** A request builder with the model, the cached system prompt (plus the shared guardrails) and the effort set. */
  fun base(system: String, maxTokens: Long, effort: OutputConfig.Effort = effort(), jsonSchema: Map<String, Any>? = null): MessageCreateParams.Builder {
    val output = OutputConfig.builder().effort(effort)
    if (jsonSchema != null) {
      output.format(
        JsonOutputFormat.builder()
          .schema(JsonOutputFormat.Schema.builder().additionalProperties(jsonSchema.mapValues { JsonValue.from(it.value) }).build())
          .build(),
      )
    }
    return MessageCreateParams.builder()
      .model(model)
      .maxTokens(maxTokens)
      .systemOfTextBlockParams(listOf(TextBlockParam.builder().text(system + "\n\n" + Prompts.GUARDRAILS).cacheControl(CacheControlEphemeral.builder().build()).build()))
      .outputConfig(output.build())
  }

  fun create(params: MessageCreateParams, meter: UsageMeter): Message {
    if (!enabled) throw AiUnavailable("AI provider disabled")
    val message = try {
      client.messages().create(params)
    } catch (e: RateLimitException) {
      throw AiUnavailable("rate limited", e)
    } catch (e: AnthropicServiceException) {
      log.warn("Claude API error {}: {}", e.statusCode(), e.message)
      throw AiUnavailable("api error ${e.statusCode()}", e)
    } catch (e: Exception) {
      log.warn("Claude call failed: {}", e.toString())
      throw AiUnavailable("call failed", e)
    }
    val u = message.usage()
    meter.add(u.inputTokens() + (u.cacheCreationInputTokens().orElse(0L)) + (u.cacheReadInputTokens().orElse(0L)), u.outputTokens(), u.cacheReadInputTokens().orElse(0L))
    if (message.stopReason().orElse(null) == StopReason.REFUSAL) throw AiUnavailable("refusal")
    return message
  }

  /** The concatenated text blocks of a response. */
  fun text(message: Message): String = message.content().mapNotNull { b -> b.text().orElse(null)?.text() }.joinToString("")
}
