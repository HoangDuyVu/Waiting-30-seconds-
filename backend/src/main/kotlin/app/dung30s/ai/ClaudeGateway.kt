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

  /** Which model an agent runs on. MAIN: the investigation agent. FAST: light agents. RESEARCH: research and curation. */
  enum class Tier { MAIN, FAST, RESEARCH }

  private fun id(m: String) = if (bedrock && !m.startsWith("anthropic.")) "anthropic.$m" else m

  /** Bedrock model ids carry an "anthropic." prefix. */
  val model: String = id(props.ai.model)
  val fastModel: String = id(props.ai.fastModel.ifBlank { props.ai.model })
  val researchModel: String = id(props.ai.researchModel.ifBlank { props.ai.model })

  fun modelFor(tier: Tier) = when (tier) { Tier.MAIN -> model; Tier.FAST -> fastModel; Tier.RESEARCH -> researchModel }

  companion object {
    /**
     * USD per million tokens: input, output, cache read (from the official model list). Cache writes cost 1.25x input.
     * Haiku's cache-read price is not listed in our reference; 0.1x input is assumed.
     */
    val PRICES: Map<String, Triple<Double, Double, Double>> = mapOf(
      "opus-5-5" to Triple(4.0, 20.0, 0.20),
      "sonnet-5-5" to Triple(2.0, 10.0, 0.10),
      "haiku-5-5" to Triple(0.10, 0.50, 0.01),
    )

    fun priceOf(model: String): Triple<Double, Double, Double>? = PRICES.entries.firstOrNull { model.contains(it.key) }?.value
  }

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
    LoggerFactory.getLogger(javaClass).info("AI provider: {} (models: main {}, fast {}, research {})", if (!enabled) "rule-based fallback" else if (bedrock) "bedrock" else "anthropic", model, fastModel, researchModel)
  }

  fun effort(level: String = props.ai.effort): OutputConfig.Effort = when (level.lowercase()) {
    "low" -> OutputConfig.Effort.LOW
    "high" -> OutputConfig.Effort.HIGH
    "xhigh" -> OutputConfig.Effort.XHIGH
    "max" -> OutputConfig.Effort.MAX
    else -> OutputConfig.Effort.MEDIUM
  }

  /** A request builder with the model, the cached system prompt (plus the shared guardrails) and the effort set. */
  fun base(system: String, maxTokens: Long, effort: OutputConfig.Effort = effort(), jsonSchema: Map<String, Any>? = null, tier: Tier = Tier.MAIN): MessageCreateParams.Builder {
    val output = OutputConfig.builder().effort(effort)
    if (jsonSchema != null) {
      output.format(
        JsonOutputFormat.builder()
          .schema(JsonOutputFormat.Schema.builder().additionalProperties(jsonSchema.mapValues { JsonValue.from(it.value) }).build())
          .build(),
      )
    }
    return MessageCreateParams.builder()
      .model(modelFor(tier))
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
    val write = u.cacheCreationInputTokens().orElse(0L)
    val read = u.cacheReadInputTokens().orElse(0L)
    val (pin, pout, pread) = priceOf(params.model().asString()) ?: Triple(props.ai.inputPricePerMtok, props.ai.outputPricePerMtok, props.ai.inputPricePerMtok * 0.1)
    val cost = (u.inputTokens() * pin + write * pin * 1.25 + read * pread + u.outputTokens() * pout).toLong()
    meter.add(u.inputTokens() + write + read, u.outputTokens(), read, cost)
    if (message.stopReason().orElse(null) == StopReason.REFUSAL) throw AiUnavailable("refusal")
    return message
  }

  /** The concatenated text blocks of a response. */
  fun text(message: Message): String = message.content().mapNotNull { b -> b.text().orElse(null)?.text() }.joinToString("")
}
