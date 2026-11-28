package app.dung30s.auth

import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.config.AppProperties
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class AuthResult(val token: String, val user: UserView)

data class UserView(val id: UUID, val name: String, val email: String?, val guest: Boolean, val role: String)

fun User.view() = UserView(id, name, email, guest, role)

@Service
class AuthService(
  private val users: UserRepository,
  private val encoder: PasswordEncoder,
  private val jwt: JwtEncoder,
  private val props: AppProperties,
) {
  private val guestsByIp = ConcurrentHashMap<String, Pair<LocalDate, AtomicInteger>>()

  @Transactional
  fun guest(ip: String): AuthResult {
    val today = LocalDate.now()
    val slot = guestsByIp.compute(ip) { _, old -> if (old == null || old.first != today) today to AtomicInteger() else old }!!
    if (slot.second.incrementAndGet() > props.quota.guestsPerIpPerDay) {
      throw ApiException(HttpStatus.TOO_MANY_REQUESTS, "Quá nhiều lượt dùng thử từ mạng này. Hãy đăng ký tài khoản.", "quota")
    }
    val user = users.save(User(name = "Khách", guest = true))
    return AuthResult(issue(user), user.view())
  }

  @Transactional
  fun register(email: String, password: String, name: String, upgradeFrom: UUID?): AuthResult {
    val mail = email.trim().lowercase()
    if (!mail.matches(Regex("""[^@\s]+@[^@\s]+\.[^@\s]+"""))) throw BadInput("Email chưa đúng")
    if (password.length < 8) throw BadInput("Mật khẩu cần ít nhất 8 ký tự")
    if (users.findByEmail(mail) != null) throw ApiException(HttpStatus.CONFLICT, "Email này đã có tài khoản", "exists")
    val role = if (mail in props.auth.adminEmails.map { it.lowercase() }) "ADMIN" else "USER"
    // A guest who signs up keeps their profile and history: the same row becomes a real account.
    val current = upgradeFrom?.let { users.findById(it).orElse(null) }?.takeIf { it.guest }
    val user = (current ?: User(name = name, guest = false)).apply {
      this.email = mail
      this.passwordHash = encoder.encode(password)
      this.name = name.ifBlank { mail.substringBefore('@') }
      this.guest = false
      this.role = role
    }
    users.save(user)
    return AuthResult(issue(user), user.view())
  }

  fun login(email: String, password: String): AuthResult {
    val user = users.findByEmail(email.trim().lowercase())
    if (user?.passwordHash == null || !encoder.matches(password, user.passwordHash)) {
      throw ApiException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu chưa đúng", "auth")
    }
    return AuthResult(issue(user), user.view())
  }

  private fun issue(user: User): String {
    val now = Instant.now()
    val claims = JwtClaimsSet.builder()
      .subject(user.id.toString())
      .issuedAt(now)
      .expiresAt(now.plus(if (user.guest) 2 else props.auth.tokenDays, ChronoUnit.DAYS))
      .claim("role", user.role)
      .claim("guest", user.guest)
      .build()
    val header = JwsHeader.with(MacAlgorithm.HS256).build()
    return jwt.encode(JwtEncoderParameters.from(header, claims)).tokenValue
  }
}

/** The signed-in user of the current request. */
fun currentUserId(): UUID {
  val principal = SecurityContextHolder.getContext().authentication?.principal
  if (principal !is Jwt) throw ApiException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập", "auth")
  return UUID.fromString(principal.subject)
}

fun currentUserIdOrNull(): UUID? = (SecurityContextHolder.getContext().authentication?.principal as? Jwt)?.subject?.let(UUID::fromString)
