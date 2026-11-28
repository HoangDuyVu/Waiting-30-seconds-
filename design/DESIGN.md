# Design: Dừng 30 Giây

Phong cách: **bố cục kiểu MoMo** (thẻ trắng bo tròn trên nền xám nhạt, lưới icon, thanh tab 5 ô có nút giữa nổi) **+ mèo Tofu** (lấy từ Tofu Lingo, `C:\HCMUS\English\web\src\layout\Tofu.tsx`) làm nhân vật dẫn chuyện.

Bản dựng tham khảo: [prototype.html](prototype.html). Mở trên điện thoại để xem đúng kích thước. Trên máy tính, trang tự đặt vào khung điện thoại.

## Nguyên tắc

0. **Gọn, ít chữ, giữ đủ tính năng.** Đây là app phụ, người dùng mở ra lúc đang vội:
   - Nhãn 1–2 từ. Tiêu đề tối đa 1 dòng, mô tả tối đa 1 câu ngắn.
   - Mỗi màn có một nút chính rõ ràng.
   - Dùng icon thay chữ khi có thể.
1. **Mobile trước.** Thiết kế cho màn 360–430px. Trên điện thoại thật thì full màn hình, có `safe-area-inset`. Khung điện thoại chỉ hiện ở màn ≥ 600px để demo.
2. **Mọi vùng bấm ≥ 40px** (icon tròn 44px, nút chính 52px). Nút chính luôn nằm ở đáy, trong tầm ngón cái.
3. **Font giống MoMo: font hệ thống.** SF Pro trên iPhone, Roboto trên Android. Không tải font ngoài, nên nhanh và hiển thị tiếng Việt chuẩn.
4. **Icon nội dung kiểu MoMo:** nét tròn dày 2.8, một màu chính và một chi tiết màu phụ, đặt thẳng trên nền trắng, không có ô nền. Icon điều hướng nhỏ (quay lại, đóng, chia sẻ) dùng Lucide màu xám. Không dùng emoji.

## Các màn

Thanh tab 5 ô kiểu MoMo: **Trang chủ · Chiêu mới · [Kiểm tra] · Giờ vàng · Diễn tập**. Thanh tab ẩn trong màn chat, màn kết quả và màn đăng nhập.

| Màn | Có gì |
|---|---|
| Đăng nhập | Tofu, "Tiếp tục với Google", "Đăng nhập bằng email", "Dùng thử không cần tài khoản" |
| Làm quen (5 câu) | Hiện ngay sau đăng nhập/dùng thử khi chưa có hồ sơ. Mỗi màn 1 câu, ô chọn có icon, thanh tiến độ, "Bỏ qua" |
| Hồ sơ của bạn | Tag (vai trò, nơi ở, kênh chat), **mức dễ bị nhắm** + điểm /10 + 1 câu lý do, 3 chiêu dễ gặp nhất, nút Diễn tập / Vào app |
| Trang chủ | Avatar (vào Tài khoản), khẩu hiệu, nút Kiểm tra, 4 lối tắt (Chat Tofu, Người thân, Bot chat, Lỡ chuyển), Lời hứa 30 giây, 3 chiêu mới |
| Chiêu mới | Bộ lọc nhóm, danh sách chiêu |
| **Kiểm tra = chat với Tofu** | Gửi tin nhắn như nhắn tin → Tofu "đang gõ" kèm việc đang làm → hỏi dò bằng nút trả lời nhanh → thẻ kết quả ngay trong chat → nút "Xem chi tiết" |
| Kết quả chi tiết | Mức rủi ro, giống chiêu nào, tối đa 3 dấu hiệu có câu trích (có "Xem thêm"), 1 cách kiểm chứng, 2 nút |
| Giờ vàng | Mỗi màn 1 bước trong 6 bước, thanh tiến độ |
| Diễn tập | 3 tình huống, nút Chơi |
| Tài khoản | Lượt AI hôm nay, token tháng này, token trung bình mỗi lượt, lịch sử (chỉ mức rủi ro + nhóm chiêu + ngày), người thân tin cậy, xóa dữ liệu, đăng xuất |

### Chat với Tofu

- Tin người dùng: bong bóng xanh ngọc bên phải, tối đa 5 dòng.
- Tin Tofu: bong bóng trắng bên trái, có avatar Tofu đổi nét mặt theo tình huống.
- "Đang gõ": 3 chấm nhảy + việc đang làm ("Đang đọc tin nhắn", "So với chiêu đã biết", "Đang tính điểm"). Đây chính là các bước của agent điều tra.
- Câu hỏi dò: bong bóng Tofu + hàng **nút trả lời nhanh** trên ô nhập. Không bắt người dùng gõ.
- Kết quả: thẻ màu theo mức, 3 dấu hiệu, nút "Xem chi tiết". Sau đó là nút nhanh "Báo người thân / Tôi lỡ chuyển rồi / Tin khác".
- Dòng hệ thống đầu cuộc chat: "Tofu không lưu tin nhắn của bạn".

### Làm quen: 5 câu hỏi

| # | Câu | Lựa chọn (điểm "dễ bị nhắm") |
|---|---|---|
| 1 | Bạn đang là? | Học sinh 2 · Sinh viên 2 · Đi làm 1 · Tự kinh doanh 2 · Nghỉ hưu 2 |
| 2 | Bạn sống ở đâu? | TP.HCM · Hà Nội · Đà Nẵng · Tỉnh khác (0 điểm, dùng để báo chiêu theo vùng) |
| 3 | Bạn hay nhắn tin qua đâu? (nhiều) | Zalo · Messenger · TikTok · SMS 0.5 · Telegram 1 |
| 4 | Bạn từng gặp lừa đảo chưa? | Chưa từng 0 · Suýt bị lừa 2 · Đã bị lừa 2 · Người quen bị 1 |
| 5 | Bạn đang quan tâm gì? (nhiều) | Việc làm thêm 2 · Vay tiền 2 · Đầu tư 2 · Mua bán online 1 · Hẹn hò 2 |

- Điểm cộng bằng code, tối đa 10. **Cao ≥ 7, Trung bình 4–6.9, Thấp < 4.** Màu theo thang rủi ro (đỏ / cam / xám xanh). Lý do = 2 lựa chọn nặng điểm nhất. Trọng số là bản nháp, cần chỉnh theo số liệu khảo sát.
- Mỗi thẻ chiêu có danh sách `for` (nhóm hay bị nhắm). "3 chiêu dễ gặp" = các thẻ trùng nhiều tag nhất với hồ sơ.
- Hồ sơ được dùng ở: trang chủ ("Dành cho bạn"), bộ lọc "Dành cho bạn" ở Chiêu mới, lời chào của Tofu ("Chào sinh viên ở TP.HCM!"), thẻ hồ sơ ở Tài khoản (có "Làm lại"). Bản thật: gửi hồ sơ kèm vào ngữ cảnh cho agent điều tra.
- Lưu theo tài khoản, xóa được bằng "Xóa dữ liệu của tôi". Không hỏi tên, tuổi chính xác hay số điện thoại.

### Tài khoản và hạn mức AI

- Đăng nhập: Amazon Cognito (Google hoặc email). Khách: 3 lượt/ngày; đã đăng nhập: 20 lượt/ngày (số tạm).
- Hạn mức và token **phải đếm ở backend** theo tài khoản, hoặc theo thiết bị/IP với khách. Bản mẫu đếm ở trình duyệt nên đăng xuất là đếm lại từ đầu.
- Hết lượt: Tofu báo ngay trong chat, khách thì có nút "Đăng nhập".
- Lịch sử không lưu nội dung tin nhắn. Có nút "Xóa dữ liệu của tôi" (hỏi xác nhận).

## Icon kiểu MoMo

| Tên | Màu | Dùng ở |
|---|---|---|
| `check`, `family`, `bot`, `siren`, `hand` | theo việc | 4 lối tắt trang chủ, Lời hứa |
| `image`, `trash` | xanh + vàng / đỏ + cam | Gửi ảnh trong chat, Xóa dữ liệu |
| `stop`, `phone`, `folder`, `doc`, `lock`, `shield` | theo bước | 6 bước Giờ vàng |
| `police`, `job`, `tutor`, `hotel`, `loan`, `bag` | theo nhóm chiêu | Bảng tin, ô kiểm chứng |

Hình chính có lớp màu nhạt bên trong (cùng màu, độ đậm 14%) để icon có chiều sâu như icon MoMo.

Màu icon: xanh ngọc `#00A19B`, xanh trời `#0EA5E9`, cam `#F7851F`, đỏ `#E0364B`, tím `#8B5CF6`, ngọc `#0FB5AE`, vàng `#FBBF24`.

## Màu

| Token | Giá trị | Dùng cho |
|---|---|---|
| `brand` (xanh ngọc đậm) | `#00A19B` | Nút chính, tab đang chọn, nút giữa. Tươi, đặc, lạ như MoMo nhưng là màu riêng; gợi cảm giác được bảo vệ |
| `brand-press` | `#00756F` | Gờ 3px dưới nút chính |
| `brand-ink` | `#00625E` | Chữ trên nền xanh ngọc nhạt |
| `brand-soft` | `#DFF5F3` | Nút phụ, khung câu soạn sẵn |
| `gold` | `#F5A524` | Điểm nhấn **Giờ vàng**: khăn của Tofu, bước đang làm ở Giờ vàng |
| `ink` / `ink-2` / `ink-3` | `#1D1D22` / `#686875` / `#A4A4B0` | Chữ chính / phụ / mờ |
| `bg` / `surface` | `#F3F4F7` / `#FFFFFF` | Nền trang / thẻ |
| `danger` | `#E0364B` | Mức **Rất nguy hiểm**, nhãn dấu hiệu nặng |
| `warn` | `#F2A20C` | Mức **Đáng ngờ** (chữ tối trên nền vàng) |
| `info` | `#64748B` | Mức **Chưa thấy dấu hiệu rõ** (xám xanh, để không lẫn với màu chính) |
| `done` | `#1FA463` | Chỉ cho bước đã làm xong ở Giờ vàng |

Nền trang chủ: gradient xanh ngọc nhạt – vàng kem có đường sóng ở đáy, giống phần đầu app MoMo.

### Luật màu

- **Không dùng màu chính (xanh ngọc) hay xanh lá cho kết quả kiểm tra.** Xanh lá gợi "an toàn", mà sản phẩm không bao giờ nói an toàn. Mức thấp nhất dùng xám xanh.
- **Xanh ngọc là hành động, đỏ là nguy hiểm, vàng là Giờ vàng.** Không dùng xanh ngọc cho cảnh báo, không dùng đỏ cho nút bình thường.
- **Giờ vàng giọng bình tĩnh:** nền trắng, Tofu bình thường, không phủ đỏ toàn màn hình.

## Chữ

| Cấp | Cỡ / đậm | Dùng cho |
|---|---|---|
| Kết luận | 26 / 700 | Tên mức rủi ro |
| Câu hỏi | 22 / 700 | Câu hỏi dò |
| Slogan | 20 / 700 | Thẻ đầu trang chủ |
| Tiêu đề trang | 18 / 700 | Thanh trên cùng |
| Tiêu đề thẻ | 17 / 700 | "Vì sao Tofu nói vậy"... |
| Nội dung | 15 / 400–600 | Văn bản, ô chọn (600) |
| Phụ | 13 / 400 | Mô tả, chú thích |
| Nhãn | 11.5–12 / 600 | Tag, nguồn trích |

Số tiền, giờ, số tài khoản dùng `tabular-nums`.

## Hình khối

- Bo góc: nút 14, ô chọn 14, thẻ 18, khối kết luận 24, nút tròn và nhãn tròn hẳn.
- Thẻ: nền trắng, bóng rất nhẹ, không viền.
- Nút chính: phẳng như MoMo, thêm **gờ 3px** phía dưới (học từ Tofu Lingo). Bấm vào thì nút lún xuống.
- Ô chọn câu trả lời: viền 2px xám + gờ 3px; khi chọn thì viền và gờ chuyển xanh ngọc.

## Tofu

Mèo Anh lông ngắn trắng, mắt cam. Trong sản phẩm này Tofu **đeo khăn vàng** thay cho mũ tốt nghiệp: "chú mèo canh giờ vàng".

| Trạng thái | Khi nào |
|---|---|
| Bình thường | Trang chủ, nhập tin nhắn, Giờ vàng, mức "Chưa thấy dấu hiệu rõ" |
| Đang xem | Agent đang chạy, câu hỏi dò, mức "Đáng ngờ" |
| Cảnh báo (cầm biển DỪNG) | Mức "Rất nguy hiểm" |
| Khen | Lời chào trong chat, đăng nhập, diễn tập |

Tofu không bao giờ đùa trong màn Giờ vàng và màn kết quả nguy hiểm.

## Thành phần chính

- **Khối kết luận:** nền theo mức, tên mức, một câu hành động ("Đừng chuyển tiền."), Tofu bên phải.
- **Dòng dấu hiệu:** nhãn điểm (Nặng / +3 / +1), tên dấu hiệu, **đoạn trích ngắn có tô vàng chỗ khớp**. Hiện tối đa 3 dòng.
- **Dòng điểm:** một dòng nhỏ "Điểm tính bằng luật cố định, không phải AI đoán".
- **Thanh hành động:** dính đáy màn, có nền mờ dần phía trên.
- **Toast:** nền đen, chữ trắng, ở đáy màn.

## Chuyển động

- Đổi màn: mờ dần + trượt 16px, 220–320ms, `cubic-bezier(.32,.72,0,1)`.
- Bấm nút: lún 3px, 120ms.
- Tôn trọng `prefers-reduced-motion`.
