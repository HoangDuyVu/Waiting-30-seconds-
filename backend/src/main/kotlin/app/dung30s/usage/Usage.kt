package app.dung30s.usage

import app.dung30s.auth.UserRepository
import app.dung30s.common.QuotaExceeded
import app.dung30s.config.AppProperties
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Entity
@Table(name = "usage_days")
class UsageDay(
  @Id val id: UUID = UUID.randomUUID(),
  @Column(name = "user_id") val userId: UUID,
  @Column(name = "usage_date") val day: LocalDate,
  var actions: Int = 0,
  @Column(name = "input_tokens") var inputTokens: Long = 0,
  @Column(name = "output_tokens") var outputTokens: Long = 0,
  @Column(name = "cached_tokens") var cachedTokens: Long = 0,
  @Column(name = "llm_calls") var llmCalls: Int = 0,
  @Column(name = "cost_micros") var costMicros: Long = 0,
)

interface UsageDayRepository : JpaRepository<UsageDay, UUID> {
  fun findByUserIdAndDay(userId: UUID, day: LocalDate): UsageDay?

  fun findByUserIdAndDayGreaterThanEqual(userId: UUID, day: LocalDate): List<UsageDay>

  fun deleteByUserId(userId: UUID)

  @Query("select coalesce(sum(u.actions),0), coalesce(sum(u.inputTokens),0), coalesce(sum(u.outputTokens),0), coalesce(sum(u.costMicros),0), coalesce(sum(u.llmCalls),0) from UsageDay u")
  fun totals(): List<Array<Any>>
}

/** Collects the tokens of every model call made while serving one user action. */
class UsageMeter {
  val inputTokens = AtomicLong()
  val outputTokens = AtomicLong()
  val cachedTokens = AtomicLong()
  val calls = AtomicInteger()
  /** Cost in millionths of a dollar, priced per call with that call's model (see ClaudeGateway.PRICES). */
  val costMicros = AtomicLong()

  fun add(input: Long, output: Long, cached: Long, cost: Long = 0) {
    inputTokens.addAndGet(input)
    outputTokens.addAndGet(output)
    cachedTokens.addAndGet(cached)
    costMicros.addAndGet(cost)
    calls.incrementAndGet()
  }
}

data class UsageView(
  val usedToday: Int,
  val limitToday: Int,
  val tokensThisMonth: Long,
  val avgTokensPerAction: Long,
  val costThisMonthUsd: Double,
)

private val VN = ZoneId.of("Asia/Ho_Chi_Minh")

@Service
class UsageService(
  private val repo: UsageDayRepository,
  private val users: UserRepository,
  private val props: AppProperties,
) {
  fun today(): LocalDate = LocalDate.now(VN)

  fun limitFor(userId: UUID): Int = if (users.findById(userId).map { it.guest }.orElse(true)) props.quota.guestPerDay else props.quota.userPerDay

  /** Throws before any model call when the user has no AI actions left today. */
  fun ensureQuota(userId: UUID) {
    val used = repo.findByUserIdAndDay(userId, today())?.actions ?: 0
    val limit = limitFor(userId)
    if (used >= limit) {
      val guest = users.findById(userId).map { it.guest }.orElse(true)
      throw QuotaExceeded(if (guest) "Hết $limit lượt dùng thử hôm nay. Đăng ký để có thêm lượt." else "Bạn đã dùng hết $limit lượt hôm nay. Mai quay lại nhé.")
    }
  }

  /** Adds the meter's tokens to today's row; [countAction] = this was one of the user's daily AI actions. */
  @Transactional
  fun record(userId: UUID, meter: UsageMeter, countAction: Boolean = true) {
    val row = repo.findByUserIdAndDay(userId, today()) ?: UsageDay(userId = userId, day = today())
    if (countAction) row.actions += 1
    row.inputTokens += meter.inputTokens.get()
    row.outputTokens += meter.outputTokens.get()
    row.cachedTokens += meter.cachedTokens.get()
    row.llmCalls += meter.calls.get()
    row.costMicros += if (meter.costMicros.get() > 0) meter.costMicros.get() else costMicros(meter.inputTokens.get(), meter.outputTokens.get())
    repo.save(row)
  }

  fun costMicros(input: Long, output: Long): Long =
    ((input * props.ai.inputPricePerMtok + output * props.ai.outputPricePerMtok)).toLong()

  fun view(userId: UUID): UsageView {
    val month = repo.findByUserIdAndDayGreaterThanEqual(userId, today().withDayOfMonth(1))
    val actions = month.sumOf { it.actions }
    val tokens = month.sumOf { it.inputTokens + it.outputTokens }
    return UsageView(
      usedToday = month.firstOrNull { it.day == today() }?.actions ?: 0,
      limitToday = limitFor(userId),
      tokensThisMonth = tokens,
      avgTokensPerAction = if (actions == 0) 0 else tokens / actions,
      costThisMonthUsd = month.sumOf { it.costMicros } / 1_000_000.0,
    )
  }
}
