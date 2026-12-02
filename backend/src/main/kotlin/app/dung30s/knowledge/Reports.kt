package app.dung30s.knowledge

import app.dung30s.common.BadInput
import app.dung30s.common.NotFound
import app.dung30s.risk.LinkChecker
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.net.URI
import java.time.Instant
import java.util.UUID

/** A community report: a phone number, bank account number or link someone used to scam. */
@Entity
@Table(name = "reports")
class Report(
  @Id val id: UUID = UUID.randomUUID(),
  val kind: String,
  @Column(name = "value_norm") val valueNorm: String,
  @Column(name = "user_id") val userId: UUID?,
  val demo: Boolean = false,
  @Column(name = "created_at") val createdAt: Instant = Instant.now(),
  @Column(name = "display_value") val displayValue: String? = null,
  val bank: String? = null,
  val source: String? = null,
  val note: String? = null,
)

interface ReportRepository : JpaRepository<Report, UUID> {
  fun findByKindAndValueNorm(kind: String, valueNorm: String): List<Report>
  fun countByKindAndValueNorm(kind: String, valueNorm: String): Long
  fun findByUserIdAndKindAndValueNorm(userId: UUID, kind: String, valueNorm: String): Report?
  fun findByUserIdOrderByCreatedAtDesc(userId: UUID): List<Report>
  fun deleteByUserId(userId: UUID)
  fun countByUserIdAndCreatedAtAfter(userId: UUID, after: Instant): Long
}

data class ReportLookup(val value: String, val kind: String, val reports: Int, val lastReported: Instant?, val note: String)

/** A value found in a text: what kind it is, as written, normalized, and the bank named next to it. */
data class Found(val kind: String, val value: String, val norm: String, val bank: String?)

/** A saved report as the user sees it. `total` counts everyone's reports of the same value. */
data class SavedReport(val id: UUID, val kind: String, val value: String, val bank: String?, val total: Int, val already: Boolean, val at: Instant)

/**
 * Finds phone numbers, bank account numbers and links in free text, offline.
 * Phone vs account is decided by the words around the number ("stk", a bank name -> account; "sđt", "gọi", "zalo" -> phone).
 */
object ReportExtractor {
  /** Display name -> lowercase spellings people type. */
  val BANKS: Map<String, List<String>> = linkedMapOf(
    "Vietcombank" to listOf("vietcombank", "vcb"),
    "VietinBank" to listOf("vietinbank", "viettinbank"),
    "BIDV" to listOf("bidv"),
    "Agribank" to listOf("agribank", "agri"),
    "Techcombank" to listOf("techcombank", "tcb"),
    "MB" to listOf("mbbank", "mb bank", "quân đội", "quan doi", "mb"),
    "ACB" to listOf("acb"),
    "VPBank" to listOf("vpbank", "vp bank"),
    "TPBank" to listOf("tpbank", "tp bank"),
    "Sacombank" to listOf("sacombank", "scb"),
    "VIB" to listOf("vib"),
    "SHB" to listOf("shb"),
    "HDBank" to listOf("hdbank"),
    "OCB" to listOf("ocb"),
    "MSB" to listOf("msb"),
    "MoMo" to listOf("momo"),
    "ZaloPay" to listOf("zalopay"),
    "Viettel Money" to listOf("viettel money", "viettelpay"),
  )

  private val phoneRe = Regex("""(?<![\d+])(?:\+84|84|0)[ .-]?[35789]\d(?:[ .-]?\d){7}(?![\d])""")
  private val numberRe = Regex("""(?<![\d.,])\d(?:[ .-]?\d){5,18}(?![\d])""")
  private val moneyRe = Regex("""^\d{1,3}(?:[.,]\d{3})+$""")
  private val accountWords = Regex("""\b(stk|số tài khoản|so tai khoan|tài khoản|tai khoan|tk|ngân hàng|ngan hang|chuyển vào|chuyen vao|ck vào|ck vao)\b""", RegexOption.IGNORE_CASE)
  private val phoneWords = Regex("""\b(sđt|sdt|số điện thoại|so dien thoai|điện thoại|dien thoai|gọi|goi|zalo|nhắn|nhan tin|hotline|số máy|so may)\b""", RegexOption.IGNORE_CASE)

  fun bankNear(text: String, at: Int, radius: Int = 40): String? {
    val lower = text.lowercase()
    val from = (at - radius).coerceAtLeast(0)
    val to = (at + radius).coerceAtMost(lower.length)
    val window = lower.substring(from, to)
    return BANKS.entries.mapNotNull { (name, spellings) ->
      spellings.mapNotNull { s -> Regex("""(?<![\p{L}\d])${Regex.escape(s)}(?![\p{L}\d])""").find(window)?.range?.first }.minOrNull()?.let { name to kotlin.math.abs(from + it - at) }
    }.minByOrNull { it.second }?.first
  }

  fun extract(text: String): List<Found> {
    val out = mutableListOf<Found>()
    LinkChecker.extractUrls(text).forEach { url -> normalize("LINK", url)?.let { out += Found("LINK", url, it, null) } }
    for (m in numberRe.findAll(text)) {
      val raw = m.value.trim()
      if (moneyRe.matches(raw)) continue
      val after = text.substring(m.range.last + 1).take(6).lowercase()
      if (Regex("""^\s?(đ|d\b|k\b|vnd|vnđ|tr\b|triệu|trieu|nghìn|nghin|lần|%)""").containsMatchIn(after)) continue
      val digits = raw.filter(Char::isDigit)
      val before = text.substring((m.range.first - 30).coerceAtLeast(0), m.range.first)
      val bank = bankNear(text, m.range.first)
      val looksPhone = phoneRe.matches(raw)
      // The cue nearest before the number wins: "STK … Techcombank hoặc gọi chị 0933 111 222" is a phone number.
      val phoneCue = phoneWords.findAll(before).lastOrNull()?.range?.last ?: -1
      val lowerBefore = before.lowercase()
      val accountCue = maxOf(accountWords.findAll(before).lastOrNull()?.range?.last ?: -1, BANKS.values.flatten().maxOf { lowerBefore.lastIndexOf(it) })
      val kind = when {
        looksPhone && phoneCue > accountCue -> "PHONE"
        accountWords.containsMatchIn(before) || bank != null -> if (looksPhone && phoneWords.containsMatchIn(before) && bank == null) "PHONE" else "ACCOUNT"
        looksPhone -> "PHONE"
        digits.length in 6..19 -> "ACCOUNT"
        else -> continue
      }
      normalize(kind, raw)?.let {
        out += Found(kind, raw, it, if (kind == "ACCOUNT") bank else null)
      }
    }
    return out.distinctBy { it.kind to it.norm }.take(10)
  }

  /** Canonical form used to match reports, or null when the value is not a valid one of that kind. */
  fun normalize(kind: String, value: String): String? = when (kind) {
    "PHONE" -> value.filter(Char::isDigit).let { if (it.startsWith("84") && it.length == 11) "0" + it.drop(2) else it }.takeIf { it.length == 10 && it.startsWith("0") }
    "ACCOUNT" -> value.filter(Char::isDigit).takeIf { it.length in 6..19 }
    "LINK" -> {
      val v = value.trim().let { if (it.contains("://")) it else "http://$it" }
      runCatching { URI(v.replace(" ", "")).host }.getOrNull()?.lowercase()?.removePrefix("www.")?.takeIf { it.contains('.') && it.length >= 4 }
    }
    else -> null
  }
}

@Service
class ReportService(private val repo: ReportRepository) {
  private val labels = mapOf("ACCOUNT" to "Số tài khoản", "PHONE" to "Số điện thoại", "LINK" to "Link")

  /** Kind of a single typed value (the legacy form and the agent's lookups). */
  fun guessKind(value: String): String = ReportExtractor.extract(value).firstOrNull()?.kind ?: run {
    val digits = value.filter(Char::isDigit)
    if (value.contains('.') && digits.length < value.length / 2) "LINK" else "ACCOUNT"
  }

  fun normalize(kind: String, value: String): String =
    ReportExtractor.normalize(kind, value) ?: value.trim().lowercase()

  fun lookup(value: String): ReportLookup {
    val kind = guessKind(value)
    val norm = normalize(kind, value)
    val hits = repo.findByKindAndValueNorm(kind, norm)
    val label = labels[kind]
    val note = if (hits.isEmpty()) "$label chưa bị ai báo cáo. Không có nghĩa là an toàn." else "$label đã bị cộng đồng báo cáo ${hits.size} lần."
    return ReportLookup(value, kind, hits.size, hits.maxOfOrNull { it.createdAt }, note)
  }

  fun count(kind: String, norm: String): Int = repo.countByKindAndValueNorm(kind, norm).toInt()

  /** Saves one report. A user reporting the same value twice gets their first report back. */
  @Transactional
  fun save(userId: UUID?, kind: String, value: String, bank: String?, source: String, note: String? = null): SavedReport {
    if (kind !in labels) throw BadInput("Loại báo cáo không hợp lệ")
    val norm = ReportExtractor.normalize(kind, value) ?: throw BadInput(
      when (kind) {
        "PHONE" -> "Số điện thoại cần 10 số, bắt đầu bằng 0"
        "ACCOUNT" -> "Số tài khoản cần từ 6 đến 19 chữ số"
        else -> "Link chưa đúng, ví dụ: abc-xyz.com"
      },
    )
    val cleanBank = bank?.takeIf { it in ReportExtractor.BANKS.keys }
    if (userId != null) {
      repo.findByUserIdAndKindAndValueNorm(userId, kind, norm)?.let { return it.view(already = true) }
    }
    val r = repo.save(Report(kind = kind, valueNorm = norm, userId = userId, displayValue = value.trim().take(200), bank = cleanBank, source = source, note = note?.take(300)))
    return r.view(already = false)
  }

  /** Legacy single-value report from the old form. */
  fun add(value: String, userId: UUID?): ReportLookup {
    save(userId, guessKind(value), value, null, "form")
    return lookup(value)
  }

  /** Undo: a user can remove only their own report. */
  @Transactional
  fun remove(userId: UUID, id: UUID) {
    val r = repo.findById(id).orElseThrow { NotFound("Không tìm thấy báo cáo") }
    if (r.userId != userId) throw NotFound("Không tìm thấy báo cáo")
    repo.delete(r)
  }

  /** Daily cap on reports per user (the cap depends on the role, see RoleLimits). */
  fun ensureDailyCap(userId: UUID, adding: Int, cap: Int) {
    val today = repo.countByUserIdAndCreatedAtAfter(userId, Instant.now().minusSeconds(86_400))
    if (today + adding > cap) throw app.dung30s.common.ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "Hôm nay bạn đã báo nhiều rồi, mai báo tiếp nhé", "quota")
  }

  fun mine(userId: UUID): List<SavedReport> = repo.findByUserIdOrderByCreatedAtDesc(userId).map { it.view(already = true) }

  private fun Report.view(already: Boolean) =
    SavedReport(id, kind, displayValue ?: valueNorm, bank, count(kind, valueNorm), already, createdAt)
}

/** A few clearly fake values so the demo can show a hit. They are marked demo and use impossible numbers. */
@Component
class DemoReportSeeder(private val repo: ReportRepository) : ApplicationRunner {
  override fun run(args: ApplicationArguments) {
    if (repo.count() > 0) return
    listOf("ACCOUNT" to "000012345678", "ACCOUNT" to "000012345678", "ACCOUNT" to "000099990000", "LINK" to "momo-hoantien.xyz", "LINK" to "vietcombank-xacthuc.top")
      .forEach { (k, v) -> repo.save(Report(kind = k, valueNorm = v, userId = null, demo = true, displayValue = v, source = "demo")) }
  }
}
