package app.dung30s.risk

/** Group A decides the level on its own; B is worth 3 points, C 1 point (plan section 5B). */
enum class Group(val points: Int) { A(0), B(3), C(1) }

data class Signal(val code: String, val group: Group, val name: String, val description: String)

object Signals {
  val all: List<Signal> = listOf(
    Signal("A1", Group.A, "Đòi mã OTP, mật khẩu hoặc mã PIN", "Yêu cầu đọc, gửi hoặc nhập mã OTP, mã xác thực, mật khẩu, mã PIN."),
    Signal("A2", Group.A, "Bắt cài app, bấm link hoặc chia sẻ màn hình", "Yêu cầu cài ứng dụng qua link/file .apk, chia sẻ màn hình, điều khiển máy từ xa."),
    Signal("A3", Group.A, "Tự xưng cơ quan nhà nước, đòi chuyển tiền", "Tự xưng công an, viện kiểm sát, tòa án, thuế... và yêu cầu chuyển tiền để xác minh hoặc chứng minh trong sạch."),
    Signal("A4", Group.A, "Đòi chuyển vào \"tài khoản an toàn\"", "Yêu cầu chuyển tiền vào tài khoản an toàn, tài khoản tạm giữ, tài khoản của cơ quan."),
    Signal("A5", Group.A, "Đòi nộp phí trước để nhận tiền", "Phải nộp phí trước để được giải ngân, nhận thưởng, hoàn tiền, rút tiền hoặc rút lãi."),
    Signal("A6", Group.A, "Bắt giữ bí mật hoặc tự cách ly", "Cấm kể với gia đình, bạn bè, ngân hàng; yêu cầu ra khách sạn ở một mình, tắt máy với người thân."),
    Signal("B1", Group.B, "Giục gấp, đe dọa, đặt hạn chót", "Thúc làm ngay, hạn chót tính bằng phút/giờ, dọa khởi tố, phạt, khóa tài khoản."),
    Signal("B2", Group.B, "Người lạ, chưa từng gặp ngoài đời", "Người gửi là người lạ, chỉ quen qua mạng."),
    Signal("B3", Group.B, "Thu nhập hoặc lợi nhuận cao bất thường", "Lương, hoa hồng, lãi cao bất thường so với công việc."),
    Signal("B4", Group.B, "Phải nạp tiền, đặt cọc hoặc làm nhiệm vụ trước", "Yêu cầu nạp tiền, ứng tiền, đặt cọc, làm nhiệm vụ trước mới được nhận."),
    Signal("B5", Group.B, "Tài khoản nhận là cá nhân, không khớp tên tổ chức", "Tên chủ tài khoản nhận tiền là cá nhân, không trùng tổ chức họ tự xưng."),
    Signal("B6", Group.B, "Kéo sang kênh chat riêng", "Rủ chuyển sang Telegram, Zalo, WhatsApp... khác nơi gặp ban đầu."),
    Signal("B7", Group.B, "Đòi ảnh căn cước, khuôn mặt hoặc thông tin tài khoản", "Yêu cầu chụp CCCD, ảnh chân dung, quay mặt, thông tin thẻ/tài khoản."),
    Signal("B8", Group.B, "Đang bị giữ máy, phải làm theo ngay", "Người dùng đang nghe điện thoại với họ trong lúc được bảo chuyển tiền."),
    Signal("B9", Group.B, "Né tránh kiểm chứng", "Từ chối gặp mặt, gọi điện thường, gọi lại qua kênh chính thức, nhận hàng rồi trả tiền; viện cớ bận, sóng yếu, ở nước ngoài."),
    Signal("C1", Group.C, "Link lạ hoặc tên miền không chính thức", "Có đường link rút gọn, tên miền lạ hoặc giả tên tổ chức."),
    Signal("C2", Group.C, "Số điện thoại lạ, đầu số nước ngoài", "Liên hệ từ số có đầu số nước ngoài hoặc số lạ."),
    Signal("C3", Group.C, "Xưng hô, chính tả bất thường", "Cách xưng hô, chính tả không giống tổ chức họ tự xưng."),
    Signal("C4", Group.C, "Đã chuyển một lần, đang bị đòi thêm", "Đã chuyển tiền và đang bị yêu cầu chuyển thêm để rút/lấy lại."),
    // From our own data rather than from the text: the community report table.
    Signal("R1", Group.B, "Số tài khoản, số điện thoại hoặc link đã bị cộng đồng báo cáo", "Giá trị trong tin nhắn trùng với báo cáo lừa đảo của người dùng khác."),
  )

  private val byCode = all.associateBy { it.code }

  fun get(code: String): Signal? = byCode[code.uppercase()]

  /** The signal table as it appears in the agent's system prompt. */
  fun promptTable(): String = all.joinToString("\n") { "- ${it.code} (nhóm ${it.group}): ${it.name}. ${it.description}" }
}
