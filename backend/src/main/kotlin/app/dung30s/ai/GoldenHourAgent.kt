package app.dung30s.ai

import app.dung30s.security.Guard
import app.dung30s.common.Json
import app.dung30s.usage.UsageMeter
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

data class RecoveryFacts(
  val amount: String = "",
  val time: String = "",
  val receiverAccount: String = "",
  val receiverName: String = "",
  val receiverBank: String = "",
  val transactionId: String = "",
  val scammerContacts: List<String> = emptyList(),
  val scammerLinks: List<String> = emptyList(),
  val channel: String = "",
  val timeline: List<String> = emptyList(),
)

/**
 * Giờ vàng (plan 6A, agent 3): reads a transfer receipt, chat screenshot or a short story and pulls out
 * the facts the bank and the police ask for. The model only extracts; the scripts are fixed templates
 * filled in by code, and bank hotlines come from a table the team checks by hand, never from the model.
 */
@Component
class GoldenHourAgent(private val claude: ClaudeGateway) {
  private val log = LoggerFactory.getLogger(javaClass)

  private val schema = Tools.objectSchema(
    mapOf(
      "so_tien" to Tools.str("Số tiền đã chuyển, kèm đơn vị, ví dụ 15.000.000đ"),
      "thoi_gian" to Tools.str("Giờ và ngày chuyển"),
      "tai_khoan_nhan" to Tools.str("Số tài khoản nhận"),
      "ten_nguoi_nhan" to Tools.str("Tên chủ tài khoản nhận"),
      "ngan_hang_nhan" to Tools.str("Ngân hàng hoặc ví nhận"),
      "ma_giao_dich" to Tools.str("Mã giao dịch"),
      "lien_he_ke_lua" to Tools.strArray("Số điện thoại, tên Zalo/Facebook/Telegram của kẻ lừa"),
      "link_ke_lua" to Tools.strArray("Đường link kẻ lừa gửi"),
      "kenh" to Tools.str("Kênh bị tiếp cận: Zalo, Facebook, điện thoại..."),
      "dong_thoi_gian" to Tools.strArray("Các mốc sự việc theo thứ tự"),
    ),
  )

  fun extract(text: String, imageBase64: String?, imageType: String?, meter: UsageMeter): Pair<RecoveryFacts, String> {
    if (claude.enabled && (text.isNotBlank() || imageBase64 != null)) {
      try {
        val blocks = buildList {
          if (imageBase64 != null) add(ContentBlockParam.ofImage(Base64ImageSource.builder().data(imageBase64).mediaType(Base64ImageSource.MediaType.of(imageType ?: "image/png")).build()))
          add(ContentBlockParam.ofText(Guard.wrap("du_lieu", text.take(6000)) + Guard.injectionNote(Guard.inspect(text))))
        }
        val params = claude.base(Prompts.recovery, 3000, claude.effort("low"), schema, ClaudeGateway.Tier.FAST).addUserMessageOfContentBlockParams(blocks).build()
        val o = Json.read<Map<String, Any?>>(claude.text(claude.create(params, meter)))
        fun s(k: String) = (o[k] as? String).orEmpty().trim()

        @Suppress("UNCHECKED_CAST")
        fun l(k: String) = (o[k] as? List<String>).orEmpty().map(String::trim).filter(String::isNotBlank)
        return RecoveryFacts(s("so_tien"), s("thoi_gian"), s("tai_khoan_nhan"), s("ten_nguoi_nhan"), s("ngan_hang_nhan"), s("ma_giao_dich"), l("lien_he_ke_lua"), l("link_ke_lua"), s("kenh"), l("dong_thoi_gian")) to "ai"
      } catch (e: AiUnavailable) {
        log.info("Recovery extraction fell back to rules: {}", e.message)
      } catch (e: Exception) {
        log.warn("Recovery output unreadable: {}", e.toString())
      }
    }
    return rules(text) to "rules"
  }

  /** Regex extraction for when no model is available. */
  fun rules(text: String): RecoveryFacts {
    val amount = Regex("""\d{1,3}(?:[.,]\d{3})+ ?(?:đ|d|vnd|vnđ|VND)?|\d+ ?(?:triệu|tr|k|nghìn)\b""", RegexOption.IGNORE_CASE).find(text)?.value.orEmpty()
    val time = Regex("""\d{1,2}[:h]\d{2}(?:[^\n\d]{0,6}\d{1,2}/\d{1,2}(?:/\d{2,4})?)?""").find(text)?.value.orEmpty()
    val account = Regex("""(?<![\d])\d{8,16}(?![\d])""").findAll(text).map { it.value }.firstOrNull { !it.startsWith("0") || it.length != 10 }.orEmpty()
    val phones = Regex("""(?<![\d])(?:\+84|0)\d{9}(?![\d])""").findAll(text).map { it.value }.distinct().toList()
    val name = Regex("""\b[A-ZĐ]{2,}(?: [A-ZĐ]{1,}){1,4}\b""").find(text)?.value.orEmpty()
    val banks = listOf("Vietcombank", "Techcombank", "MB", "MBBank", "BIDV", "VietinBank", "Agribank", "TPBank", "VPBank", "ACB", "Sacombank", "MoMo", "ZaloPay", "VIB", "SHB", "OCB")
    val bank = banks.firstOrNull { text.contains(it, ignoreCase = true) }.orEmpty()
    val links = app.dung30s.risk.LinkChecker.extractUrls(text)
    return RecoveryFacts(amount, time, account, name, bank, "", phones, links, "", emptyList())
  }

  fun bankScript(f: RecoveryFacts): String = buildString {
    append("Tôi vừa bị lừa chuyển khoản")
    if (f.amount.isNotBlank()) append(" ").append(f.amount)
    if (f.time.isNotBlank()) append(" lúc ").append(f.time)
    if (f.receiverAccount.isNotBlank()) append(" tới tài khoản ").append(f.receiverAccount)
    if (f.receiverName.isNotBlank()) append(", tên ").append(f.receiverName)
    if (f.receiverBank.isNotBlank()) append(", ngân hàng ").append(f.receiverBank)
    if (f.transactionId.isNotBlank()) append(", mã giao dịch ").append(f.transactionId)
    append(". Đề nghị ngân hàng tra soát và hỗ trợ phong tỏa tài khoản nhận.")
  }

  /** A draft the user completes and checks against the official form before filing. */
  fun policeReport(f: RecoveryFacts, story: String): String = buildString {
    appendLine("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM")
    appendLine("Độc lập - Tự do - Hạnh phúc")
    appendLine()
    appendLine("ĐƠN TRÌNH BÁO (bản nháp, cần đối chiếu mẫu của cơ quan công an)")
    appendLine("Kính gửi: Công an phường/xã ........................")
    appendLine()
    appendLine("Tôi tên: ........................  Số CCCD: ........................")
    appendLine("Địa chỉ: ........................  Số điện thoại: ........................")
    appendLine()
    appendLine("Tôi xin trình báo sự việc bị lừa đảo chiếm đoạt tài sản như sau:")
    if (f.timeline.isNotEmpty()) f.timeline.forEachIndexed { i, t -> appendLine("${i + 1}. $t") } else if (story.isNotBlank()) appendLine(story.take(1500))
    appendLine()
    appendLine("Thông tin giao dịch:")
    appendLine("- Số tiền: ${f.amount.ifBlank { "......" }}")
    appendLine("- Thời gian: ${f.time.ifBlank { "......" }}")
    appendLine("- Tài khoản nhận: ${f.receiverAccount.ifBlank { "......" }} - ${f.receiverName.ifBlank { "......" }} - ${f.receiverBank.ifBlank { "......" }}")
    if (f.transactionId.isNotBlank()) appendLine("- Mã giao dịch: ${f.transactionId}")
    if (f.scammerContacts.isNotEmpty()) appendLine("- Liên hệ của đối tượng: ${f.scammerContacts.joinToString()}")
    if (f.scammerLinks.isNotEmpty()) appendLine("- Đường link đối tượng gửi: ${f.scammerLinks.joinToString()}")
    appendLine()
    appendLine("Kèm theo: ảnh chụp tin nhắn, biên lai chuyển khoản.")
    appendLine("Đề nghị cơ quan công an xem xét, điều tra, xử lý theo quy định.")
    appendLine()
    appendLine("Người trình báo (ký, ghi rõ họ tên)")
  }
}
