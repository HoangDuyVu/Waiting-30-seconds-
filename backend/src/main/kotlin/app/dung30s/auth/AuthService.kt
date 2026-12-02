package app.dung30s.auth

import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.common.NotFound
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
  private val tokens: TokenCheck,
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
    checkNewPassword(password)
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

  /** [ip] keys the wrong-password limit, so nobody can lock others (the judges share one login) out of an account. */
  fun login(email: String, password: String, ip: String = "-"): AuthResult {
    val mail = email.trim().lowercase()
    val key = "login|$ip|$mail"
    tooManyMisses(key)
    val user = users.findByEmail(mail)
    if (user?.passwordHash == null || !encoder.matches(password, user.passwordHash)) {
      miss(key)
      throw ApiException(HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu chưa đúng", "auth")
    }
    return AuthResult(issue(user), user.view())
  }

  // Wrong passwords: after MAX_MISSES within MISS_WINDOW the same key waits.
  private val misses = ConcurrentHashMap<String, MutableList<Instant>>()

  private fun tooManyMisses(key: String) {
    val list = misses[key] ?: return
    val recent = synchronized(list) { list.removeIf { it.isBefore(Instant.now().minus(MISS_WINDOW)) }; list.size }
    if (recent >= MAX_MISSES) throw ApiException(HttpStatus.TOO_MANY_REQUESTS, "Sai mật khẩu nhiều lần, thử lại sau 15 phút", "quota")
  }

  private fun miss(key: String) {
    val list = misses.computeIfAbsent(key) { mutableListOf() }
    synchronized(list) { list.add(Instant.now()) }
  }

  /** Checks the password of a signed-in account (change password, delete account), with the same wrong-password limit. */
  private fun checkPassword(user: User, password: String, message: String) {
    val key = "account|${user.id}"
    tooManyMisses(key)
    if (!encoder.matches(password, user.passwordHash)) { miss(key); throw BadInput(message) }
  }

  companion object {
    const val MAX_MISSES = 10
    val MISS_WINDOW: java.time.Duration = java.time.Duration.ofMinutes(15)
  }

  /** Signs out every other device: their tokens are older than the change. This device gets a fresh token. */
  @Transactional
  fun changePassword(userId: UUID, current: String, next: String): AuthResult {
    val user = account(userId)
    checkPassword(user, current, "Mật khẩu hiện tại chưa đúng")
    checkNewPassword(next)
    if (encoder.matches(next, user.passwordHash)) throw BadInput("Mật khẩu mới cần khác mật khẩu cũ")
    // Tokens carry whole seconds: the cut-off is the next second, and the new token is dated to it.
    val at = Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(1)
    user.passwordHash = encoder.encode(next)
    user.passwordChangedAt = at
    users.save(user)
    tokens.refuseBefore(user.id, at)
    return AuthResult(issue(user, at), user.view())
  }

  @Transactional
  fun rename(userId: UUID, name: String): UserView {
    val user = users.findById(userId).orElseThrow { NotFound("Tài khoản không còn") }
    if (user.guest) throw BadInput("Tạo tài khoản trước để đặt tên")
    val clean = name.trim().replace(Regex("""\s+"""), " ")
    if (clean.isEmpty() || clean.length > 40) throw BadInput("Tên cần từ 1 đến 40 ký tự")
    user.name = clean
    return users.save(user).view()
  }

  /** Checks the password before the account is deleted; the caller deletes the data. */
  fun confirmDelete(userId: UUID, password: String): User {
    val user = account(userId)
    checkPassword(user, password, "Mật khẩu chưa đúng")
    return user
  }

  @Transactional
  fun delete(user: User) {
    users.delete(user)
    tokens.refuseAll(user.id)
  }

  /** A real account (not a guest) that is not a shared, locked login. */
  private fun account(userId: UUID): User {
    val user = users.findById(userId).orElseThrow { NotFound("Tài khoản không còn") }
    if (user.guest || user.passwordHash == null) throw BadInput("Tài khoản dùng thử chưa có mật khẩu")
    if (user.email in props.auth.lockedEmails.map { it.lowercase() }) {
      throw ApiException(HttpStatus.FORBIDDEN, "Tài khoản dùng chung cho giám khảo: không đổi mật khẩu hay xóa được", "locked")
    }
    return user
  }

  private fun checkNewPassword(password: String) {
    if (password.length < 8) throw BadInput("Mật khẩu cần ít nhất 8 ký tự")
    if (password.length > 72) throw BadInput("Mật khẩu tối đa 72 ký tự")
  }

  private fun issue(user: User, at: Instant = Instant.now()): String {
    val now = at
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
