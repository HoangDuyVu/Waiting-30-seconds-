package app.dung30s.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class RegisterRequest(
  @field:NotBlank(message = "Cần email") val email: String,
  @field:NotBlank(message = "Cần mật khẩu") val password: String,
  val name: String = "",
)

data class LoginRequest(
  @field:NotBlank(message = "Cần email") val email: String,
  @field:NotBlank(message = "Cần mật khẩu") val password: String,
)

@RestController
@RequestMapping("/api/auth")
class AuthController(private val auth: AuthService) {
  @PostMapping("/guest")
  fun guest(req: HttpServletRequest) = auth.guest(clientIp(req))

  /** Also upgrades a guest account in place when the request carries the guest's token. */
  @PostMapping("/register")
  fun register(@Valid @RequestBody body: RegisterRequest) = auth.register(body.email, body.password, body.name, currentUserIdOrNull())

  @PostMapping("/login")
  fun login(@Valid @RequestBody body: LoginRequest, req: HttpServletRequest) = auth.login(body.email, body.password, clientIp(req))

  private fun clientIp(req: HttpServletRequest) = req.getHeader("X-Forwarded-For")?.substringBefore(',')?.trim() ?: req.remoteAddr
}
