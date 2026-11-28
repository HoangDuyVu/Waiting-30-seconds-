package app.dung30s.auth

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "users")
class User(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(unique = true) var email: String? = null,
  @Column(name = "password_hash") var passwordHash: String? = null,
  var name: String,
  var guest: Boolean,
  var role: String = "USER",
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
)

interface UserRepository : JpaRepository<User, UUID> {
  fun findByEmail(email: String): User?
}
