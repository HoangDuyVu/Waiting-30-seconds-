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
) {
  data class Ai(
    val provider: String = "auto",
    val apiKey: String = "",
    val model: String = "claude-opus-5-5",
    val effort: String = "medium",
    val maxAgentSteps: Int = 6,
    val inputPricePerMtok: Double = 4.0,
    val outputPricePerMtok: Double = 20.0,
  )

  data class Auth(
    val jwtSecret: String = "dev-only-secret-change-me-dev-only-secret-change-me",
    val tokenDays: Long = 30,
    val adminEmails: List<String> = emptyList(),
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
  )
}
