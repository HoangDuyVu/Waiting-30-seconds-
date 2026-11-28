package app.dung30s.security

import app.dung30s.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component

/**
 * A public deployment must not run on values that are published in the repository: the dev JWT secret (anyone could
 * sign an ADMIN token) and the default admin email (anyone could register it and become admin).
 */
@Component
class StartupChecks(private val props: AppProperties) : ApplicationRunner {
  override fun run(args: ApplicationArguments) {
    val auth = props.auth
    val devSecret = auth.jwtSecret.startsWith("dev-only") || auth.jwtSecret.length < 32
    val defaultAdmin = auth.adminEmails.isEmpty() || auth.adminEmails.any { it.equals("admin@dung30s.app", ignoreCase = true) }
    if (auth.publicDeploy) {
      check(!devSecret) { "PUBLIC_DEPLOY: set JWT_SECRET to a random value of at least 32 characters" }
      check(!defaultAdmin) { "PUBLIC_DEPLOY: set ADMIN_EMAILS to the team's own address(es)" }
    } else if (devSecret || defaultAdmin) {
      LoggerFactory.getLogger(javaClass).warn("Running with development auth defaults (JWT secret / admin email). Fine locally, never in public.")
    }
  }
}
