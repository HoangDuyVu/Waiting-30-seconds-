package app.dung30s.auth

import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Refuses a token issued before its user's last password change, or whose account was deleted.
 * The cut-off per user is read once from the database and then kept in memory (one app instance).
 */
@Component
class TokenCheck(private val users: UserRepository) : OAuth2TokenValidator<Jwt> {
  private val cutoff = ConcurrentHashMap<UUID, Instant>()

  override fun validate(jwt: Jwt): OAuth2TokenValidatorResult {
    val id = runCatching { UUID.fromString(jwt.subject) }.getOrNull() ?: return refused
    val since = cutoff.computeIfAbsent(id) { users.findById(it).map { u -> u.passwordChangedAt ?: Instant.EPOCH }.orElse(Instant.MAX) }
    val issued = jwt.issuedAt ?: Instant.EPOCH
    return if (issued.isBefore(since)) refused else OAuth2TokenValidatorResult.success()
  }

  /** Tokens of this user issued before [at] stop working. */
  fun refuseBefore(userId: UUID, at: Instant) { cutoff[userId] = at }

  /** The account is gone: every token of it stops working. */
  fun refuseAll(userId: UUID) { cutoff[userId] = Instant.MAX }

  private val refused = OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_token", "Phiên đăng nhập đã hết, đăng nhập lại nhé", null))
}
