package app.dung30s.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app")
data class AppProperties(
  val ai: Ai = Ai(),
  val auth: Auth = Auth(),
  val quota: Quota = Quota(),
  val corsOrigins: List<String> = listOf("http://localhost:5173"),
  val curator: Curator = Curator(),
  val research: Research = Research(),
  val chat: Chat = Chat(),
) {
  data class Ai(
    val provider: String = "auto",
    val apiKey: String = "",
    val model: String = "claude-sonnet-5-5",
    /** Light agents (advice, reaction judge, report taker, quiz, cases, golden hour, drill). */
    val fastModel: String = "claude-haiku-5-5",
    /** Research and card curation (once a day, needs the newer web search on Opus/Sonnet). Blank = same as [model]. */
    val researchModel: String = "",
    val effort: String = "medium",
    val maxAgentSteps: Int = 6,
    val inputPricePerMtok: Double = 2.0,
    val outputPricePerMtok: Double = 10.0,
  )

  data class Auth(
    val jwtSecret: String = "dev-only-secret-change-me-dev-only-secret-change-me",
    val tokenDays: Long = 30,
    val adminEmails: List<String> = emptyList(),
    /** Shared accounts (the judges' login): nobody can change their password or delete them from the app. */
    val lockedEmails: List<String> = emptyList(),
    val publicDeploy: Boolean = false,
  )

  data class Quota(
    val guestPerDay: Int = 3,
    val userPerDay: Int = 20,
    val guestsPerIpPerDay: Int = 20,
  )

  data class Curator(
    val allowedHosts: List<String> = emptyList(),
  )

  /** The daily research agent. It only creates drafts; caps keep its web searches and model calls bounded. */
  data class Research(
    val enabled: Boolean = true,
    val maxSearches: Long = 5,
    val maxDrafts: Int = 3,
    val maxRunsPerDay: Int = 3,
    /** Links the agent may also collect for "Lướt tin" (videos and reels). They wait for a person before they show. */
    val videoHosts: List<String> = listOf("youtube.com", "youtu.be", "tiktok.com"),
    /** Articles and videos kept from one run for "Lướt tin". */
    val maxFeedItems: Int = 8,
  )

  /**
   * Limits for one chat message and one chat session with Tofu. They bound the tokens a single message can cost
   * (text, images) and how much earlier context is re-sent (the compressed session memory).
   */
  data class Chat(
    /** Characters in one message (the pasted text, a reply, a report). */
    val maxChars: Int = 1000,
    /** Screenshots in one message. */
    val maxImages: Int = 3,
    /** Size of one screenshot after the app shrinks it. */
    val maxImageKb: Int = 2048,
    /** Messages to Tofu in one session; then the user opens a new one. */
    val maxTurns: Int = 20,
    /** Earlier messages kept as a full note; older ones are merged into one line. */
    val contextTurns: Int = 3,
    /** Upper bound of the compressed session memory sent to the model. */
    val contextChars: Int = 800,
    /** A session is forgotten this long after its last message. */
    val sessionMinutes: Long = 60,
  )
}
