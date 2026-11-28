package app.dung30s.risk

import java.net.URI

data class LinkReport(val url: String, val host: String, val suspicious: Boolean, val reasons: List<String>, val officialMatch: String?)

/**
 * Offline checks on a link: shorteners, odd TLDs, raw IPs, punycode, and brand names inside a domain
 * that is not the brand's official one. Known official domains are a fixed list kept by the team.
 */
object LinkChecker {
  private val urlRegex = Regex("""(https?://[^\s<>"']+|www\.[^\s<>"']+|\b[a-z0-9-]+(\.[a-z0-9-]+)*\.(com|vn|net|org|xyz|top|club|online|site|vip|cc|io|me|info|link|shop|app|live|pro|asia|biz|ly|gl|gd|to|co|tk|ml|ga|cf|gq|ai|store|cloud|icu|buzz|work|click|fun|space|website|tech|today|page|in|us|cn|ru)(/[^\s<>"']*)?)""", RegexOption.IGNORE_CASE)

  private val shorteners = setOf("bit.ly", "tinyurl.com", "s.id", "cutt.ly", "shorturl.at", "rb.gy", "t.ly", "is.gd", "goo.gl", "tiny.cc", "rebrand.ly", "t.co", "short.gy")
  private val oddTlds = setOf("xyz", "top", "club", "online", "site", "vip", "cc", "link", "shop", "live", "pro", "biz", "info", "asia", "icu", "buzz", "fun")

  /** Brand keyword -> official registrable domains. */
  val official: Map<String, List<String>> = mapOf(
    "momo" to listOf("momo.vn"),
    "vietcombank" to listOf("vietcombank.com.vn"),
    "vcb" to listOf("vietcombank.com.vn"),
    "techcombank" to listOf("techcombank.com", "techcombank.com.vn"),
    "mbbank" to listOf("mbbank.com.vn"),
    "bidv" to listOf("bidv.com.vn"),
    "vietinbank" to listOf("vietinbank.vn"),
    "agribank" to listOf("agribank.com.vn"),
    "tpbank" to listOf("tpb.vn"),
    "vpbank" to listOf("vpbank.com.vn"),
    "acb" to listOf("acb.com.vn"),
    "sacombank" to listOf("sacombank.com.vn"),
    "shopee" to listOf("shopee.vn"),
    "lazada" to listOf("lazada.vn"),
    "tiki" to listOf("tiki.vn"),
    "dichvucong" to listOf("dichvucong.gov.vn"),
    "chinhphu" to listOf("chinhphu.vn"),
    "bocongan" to listOf("bocongan.gov.vn"),
    "congan" to listOf("bocongan.gov.vn", "congan.com.vn"),
    "vneid" to listOf("vneid.gov.vn"),
    "evn" to listOf("evn.com.vn"),
    "zalo" to listOf("zalo.me", "zalo.vn"),
    "facebook" to listOf("facebook.com", "fb.com"),
    "tiktok" to listOf("tiktok.com"),
  )

  fun extractUrls(text: String): List<String> = urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ';') }.distinct().take(5).toList()

  fun check(raw: String): LinkReport {
    val withScheme = if (raw.startsWith("http", ignoreCase = true)) raw else "http://$raw"
    val host = runCatching { URI(withScheme).host?.lowercase() }.getOrNull() ?: raw.lowercase().substringBefore('/')
    val reasons = mutableListOf<String>()
    val labels = host.split('.')
    val tld = labels.lastOrNull().orEmpty()
    val registrable = if (host.endsWith(".com.vn") || host.endsWith(".gov.vn") || host.endsWith(".edu.vn") || host.endsWith(".org.vn") || host.endsWith(".net.vn")) labels.takeLast(3).joinToString(".") else labels.takeLast(2).joinToString(".")

    if (host in shorteners || registrable in shorteners) reasons += "Link rút gọn, không thấy trang đích thật"
    if (tld in oddTlds) reasons += "Đuôi tên miền .$tld ít tổ chức uy tín dùng"
    if (host.matches(Regex("""\d+\.\d+\.\d+\.\d+"""))) reasons += "Link là địa chỉ IP, không có tên miền"
    if (host.contains("xn--")) reasons += "Tên miền dùng ký tự giả (punycode)"
    if (raw.startsWith("http://", ignoreCase = true)) reasons += "Không có https"

    var officialMatch: String? = null
    val compact = host.replace("-", "")
    for ((brand, domains) in official) {
      if (!compact.contains(brand)) continue
      if (domains.any { host == it || host.endsWith(".$it") }) {
        officialMatch = brand
        reasons.clear()
        break
      }
      reasons += "Có chữ \"$brand\" nhưng không phải tên miền chính thức (${domains.joinToString()})"
    }
    if (labels.size >= 4 && officialMatch == null && tld !in setOf("vn")) reasons += "Tên miền nhiều tầng bất thường"
    return LinkReport(raw, host, reasons.isNotEmpty(), reasons.distinct(), officialMatch)
  }
}
