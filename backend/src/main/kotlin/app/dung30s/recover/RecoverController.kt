package app.dung30s.recover

import app.dung30s.security.InputGuard
import app.dung30s.ai.ClaudeGateway
import app.dung30s.ai.GoldenHourAgent
import app.dung30s.ai.RecoveryFacts
import app.dung30s.auth.currentUserId
import app.dung30s.common.BadInput
import app.dung30s.common.Json
import app.dung30s.common.NotFound
import app.dung30s.common.TtlStore
import app.dung30s.history.CheckRecord
import app.dung30s.history.CheckRecordRepository
import app.dung30s.usage.UsageMeter
import app.dung30s.usage.UsageService
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class RecoverRequest(val text: String = "", val imageBase64: String? = null, val imageType: String? = null)

data class RecoveryStep(val key: String, val title: String, val body: String)

/** Bank hotlines must come from each bank's official site, checked by a person. Empty until the team fills them in. */
data class Hotline(val bank: String, val phone: String?, val verified: Boolean)

data class RecoveryCase(
  val caseId: String,
  val facts: RecoveryFacts,
  val bankScript: String,
  val policeReport: String,
  val steps: List<RecoveryStep>,
  val hotlines: List<Hotline>,
  val mode: String,
)

private class StoredCase(val userId: UUID, val case: RecoveryCase, val story: String, val image: ByteArray?, val imageType: String?, val createdAt: ZonedDateTime)

@RestController
@RequestMapping("/api/recover")
class RecoverController(
  private val agent: GoldenHourAgent,
  private val usage: UsageService,
  private val records: CheckRecordRepository,
  private val claude: ClaudeGateway,
  private val guard: InputGuard,
) {
  private val cases = TtlStore<StoredCase>(Duration.ofHours(2))

  private val hotlines = listOf("Vietcombank", "Techcombank", "MB Bank", "BIDV", "VietinBank", "Agribank", "TPBank", "VPBank", "ACB", "Sacombank", "MoMo")
    .map { Hotline(it, null, false) }

  private val steps = listOf(
    RecoveryStep("stop", "Dừng ngay", "Không chuyển thêm khoản nào, kể cả khi họ hứa \"chuyển nốt để lấy lại tiền\"."),
    RecoveryStep("bank", "Gọi ngân hàng của bạn ngay", "Đọc câu soạn sẵn cho tổng đài viên. Gọi số in trên thẻ hoặc trên trang chính thức của ngân hàng."),
    RecoveryStep("evidence", "Giữ chứng cứ", "Không xóa tin nhắn. Tải gói chứng cứ gồm thông tin giao dịch, dòng thời gian và ảnh."),
    RecoveryStep("police", "Trình báo công an nơi cư trú", "Mang bản nháp đơn, đối chiếu mẫu của cơ quan công an, kèm ảnh chụp và biên lai."),
    RecoveryStep("lock", "Khóa các lỗ hổng", "Nếu đã lộ mật khẩu, OTP hoặc cài app lạ: đổi mật khẩu, khóa thẻ, gỡ app."),
    RecoveryStep("again", "Cảnh giác bị lừa lần hai", "Chỉ làm việc với ngân hàng và công an. Mọi \"dịch vụ lấy lại tiền\" trên mạng đều đáng ngờ."),
  )

  @PostMapping
  fun start(@RequestBody body: RecoverRequest): RecoveryCase {
    val userId = currentUserId()
    val image = body.imageBase64?.substringAfter("base64,")
    if (body.text.isBlank() && image == null) throw BadInput("Dán mô tả ngắn hoặc gửi ảnh biên lai nhé")
    guard.enforce(userId, "recover", body.text)
    if (image != null && body.text.isBlank() && !claude.enabled) throw BadInput("Bản chạy thử chưa đọc được ảnh. Hãy gõ vài dòng mô tả.")
    usage.ensureQuota(userId)
    val meter = UsageMeter()
    val (facts, mode) = agent.extract(body.text, image, body.imageType, meter)
    usage.record(userId, meter)
    val case = RecoveryCase(UUID.randomUUID().toString(), facts, agent.bankScript(facts), agent.policeReport(facts, body.text), steps, hotlines, mode)
    cases.put(case.caseId, StoredCase(userId, case, body.text, image?.let { Base64.getDecoder().decode(it) }, body.imageType, ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))))
    records.save(CheckRecord(userId = userId, kind = "recover", level = 3, score = 0, signalCodes = "", cardId = null, title = "Giờ vàng", inputTokens = meter.inputTokens.get(), outputTokens = meter.outputTokens.get()))
    return case
  }

  /** The evidence pack: facts, timeline, the bank script, the police report draft and the uploaded image. */
  @GetMapping("/{id}/evidence.zip")
  fun evidence(@PathVariable id: String): ResponseEntity<ByteArray> {
    val stored = cases.get(id)?.takeIf { it.userId == currentUserId() } ?: throw NotFound("Hồ sơ đã hết hạn (giữ tối đa 2 giờ, không lưu lâu dài)")
    val c = stored.case
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      fun put(name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
      }
      val when_ = stored.createdAt.format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"))
      put("01-thong-tin-giao-dich.txt", buildString {
        appendLine("Lập lúc: $when_")
        appendLine("Số tiền: ${c.facts.amount}")
        appendLine("Thời gian: ${c.facts.time}")
        appendLine("Tài khoản nhận: ${c.facts.receiverAccount}")
        appendLine("Tên người nhận: ${c.facts.receiverName}")
        appendLine("Ngân hàng nhận: ${c.facts.receiverBank}")
        appendLine("Mã giao dịch: ${c.facts.transactionId}")
        appendLine("Liên hệ của đối tượng: ${c.facts.scammerContacts.joinToString()}")
        appendLine("Link đối tượng gửi: ${c.facts.scammerLinks.joinToString()}")
        appendLine("Kênh: ${c.facts.channel}")
      }.toByteArray())
      put("02-dong-thoi-gian.txt", (c.facts.timeline.ifEmpty { listOf(stored.story) }).joinToString("\n").toByteArray())
      put("03-cau-noi-voi-ngan-hang.txt", c.bankScript.toByteArray())
      put("04-don-trinh-bao-ban-nhap.txt", c.policeReport.toByteArray())
      put("05-du-lieu.json", Json.write(c.facts).toByteArray())
      stored.image?.let { put("06-anh." + (stored.imageType?.substringAfter('/') ?: "png"), it) }
    }
    return ResponseEntity.ok()
      .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"goi-chung-cu.zip\"")
      .contentType(MediaType.parseMediaType("application/zip"))
      .body(out.toByteArray())
  }
}
