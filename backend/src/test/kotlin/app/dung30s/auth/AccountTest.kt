package app.dung30s.auth

import app.dung30s.common.ApiException
import app.dung30s.common.BadInput
import app.dung30s.me.DeleteAccountRequest
import app.dung30s.me.MeController
import org.junit.jupiter.api.AfterEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

@SpringBootTest
class AccountTest {
  companion object {
    @JvmStatic
    @DynamicPropertySource
    fun props(r: DynamicPropertyRegistry) {
      r.add("spring.datasource.url") { "jdbc:h2:mem:account;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH" }
      r.add("app.ai.provider") { "mock" }
      r.add("app.auth.locked-emails") { "chung@test.vn" }
      r.add("server.port") { "0" }
    }
  }

  @Autowired lateinit var auth: AuthService
  @Autowired lateinit var decoder: JwtDecoder
  @Autowired lateinit var me: MeController
  @Autowired lateinit var users: UserRepository

  @AfterEach fun clear() = SecurityContextHolder.clearContext()

  private fun signedIn(token: String) {
    SecurityContextHolder.getContext().authentication = JwtAuthenticationToken(decoder.decode(token))
  }

  @Test fun `changing the password signs out other devices and keeps this one`() {
    val old = auth.register("doi@test.vn", "matkhau-cu-1", "Lan", null)
    val other = auth.login("doi@test.vn", "matkhau-cu-1").token
    assertFailsWith<BadInput> { auth.changePassword(old.user.id, "sai-mat-khau", "matkhau-moi-1") }
    assertFailsWith<BadInput> { auth.changePassword(old.user.id, "matkhau-cu-1", "ngan") }
    assertFailsWith<BadInput> { auth.changePassword(old.user.id, "matkhau-cu-1", "matkhau-cu-1") }

    val fresh = auth.changePassword(old.user.id, "matkhau-cu-1", "matkhau-moi-1")
    assertEquals(old.user.id.toString(), decoder.decode(fresh.token).subject)
    assertFailsWith<JwtException> { decoder.decode(other) }
    assertFailsWith<JwtException> { decoder.decode(old.token) }
    assertFailsWith<ApiException> { auth.login("doi@test.vn", "matkhau-cu-1") }
    auth.login("doi@test.vn", "matkhau-moi-1")
  }

  @Test fun `names are trimmed and bounded, guests cannot set one`() {
    val u = auth.register("ten@test.vn", "matkhau-123", "", null).user
    assertEquals("Trần Thị Mai", auth.rename(u.id, "  Trần   Thị Mai ").name)
    assertFailsWith<BadInput> { auth.rename(u.id, "   ") }
    assertFailsWith<BadInput> { auth.rename(u.id, "x".repeat(41)) }
    val guest = auth.guest("10.0.0.1").user
    assertFailsWith<BadInput> { auth.rename(guest.id, "Khách mới") }
    assertFailsWith<BadInput> { auth.changePassword(guest.id, "a", "matkhau-moi-1") }
  }

  @Test fun `deleting the account needs the password and ends every token`() {
    val a = auth.register("xoa@test.vn", "matkhau-123", "Hùng", null)
    signedIn(a.token)
    assertFailsWith<BadInput> { me.deleteAccount(DeleteAccountRequest("sai-mat-khau")) }
    me.deleteAccount(DeleteAccountRequest("matkhau-123"))
    assertFalse(users.findById(a.user.id).isPresent)
    assertFailsWith<JwtException> { decoder.decode(a.token) }
  }

  @Test fun `ten wrong passwords from one network pause that network only`() {
    auth.register("doan@test.vn", "matkhau-123", "An", null)
    repeat(AuthService.MAX_MISSES) { assertFailsWith<ApiException> { auth.login("doan@test.vn", "sai-$it", "1.1.1.1") } }
    val e = assertFailsWith<ApiException> { auth.login("doan@test.vn", "matkhau-123", "1.1.1.1") }
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.status)
    auth.login("doan@test.vn", "matkhau-123", "2.2.2.2")
  }

  @Test fun `the shared judges' account cannot be changed or deleted`() {
    val j = auth.register("chung@test.vn", "matkhau-123", "Giám khảo", null)
    val e = assertFailsWith<ApiException> { auth.changePassword(j.user.id, "matkhau-123", "matkhau-moi-1") }
    assertEquals(HttpStatus.FORBIDDEN, e.status)
    assertFailsWith<ApiException> { auth.confirmDelete(j.user.id, "matkhau-123") }
    auth.login("chung@test.vn", "matkhau-123")
  }
}
