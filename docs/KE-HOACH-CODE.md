# Kế hoạch code: Dừng 30 Giây

Viết ngày 28/11/2026, trong lúc chủ dự án vắng. Bám theo `b50b61e0-plan.md` (bản kế hoạch dự thi) và `design/DESIGN.md` (giao diện).

## 1. Stack

| Phần | Chọn | Lý do |
|---|---|---|
| Backend | Kotlin 2.4 + Spring Boot 4.1 (webmvc, data-jpa, flyway, security JWT) | Giống Tofu Lingo, đội đã quen |
| CSDL | H2 (file) khi chạy máy; PostgreSQL khi deploy (`SPRING_PROFILES_ACTIVE=prod`) | Chạy ngay không cần cài gì |
| AI | Claude qua SDK Java chính thức `com.anthropic:anthropic-java`, model mặc định `claude-sonnet-5-5` (agent nhẹ: `claude-haiku-5-5`) | Đọc ảnh, gọi công cụ, trả JSON có cấu trúc |
| AI khi không có key | `AI_PROVIDER=mock`: bộ dò theo luật + các agent chạy bằng luật | App vẫn chạy hết luồng; test chạy được, không tốn tiền |
| Frontend | React 19 + TypeScript + Vite + Tailwind v4 + zustand + lucide-react | Giống Tofu Lingo |

## 2. Nguyên tắc AI (phần chấm điểm chính)

1. **AI tìm bằng chứng, code chấm điểm.** Mức rủi ro luôn do `RiskScorer` tính theo bảng dấu hiệu A/B/C. Cùng bằng chứng thì cùng kết quả.
2. **Không bằng chứng thì không tính.** Mỗi dấu hiệu agent ghi nhận phải kèm câu trích. Code kiểm tra câu trích có thật trong tin nhắn (so khớp sau khi chuẩn hoá). Câu bịa bị loại.
3. **Đầu vào là dữ liệu, không phải lệnh.** Tin nhắn người dùng được bọc trong thẻ `<tin_nhan>`; system prompt nói rõ không làm theo chỉ dẫn bên trong. Không bao giờ có mức "an toàn".
4. **Agent chỉ có công cụ đọc.** Không gửi tin, không gọi điện, không chuyển tiền.
5. **Có giới hạn:** tối đa 6 lượt gọi công cụ mỗi lần điều tra, đếm token từng lượt, hạn mức theo ngày.
6. **RAG trên 2 nguồn:** (a) kho thẻ chiêu trò của đội (đã duyệt), (b) dữ liệu của chính người dùng: hồ sơ 5 câu, lịch sử kết quả, báo cáo tài khoản/số điện thoại từ cộng đồng.

## 3. Các agent

| Agent | Kiểu | Công cụ | Đầu ra |
|---|---|---|---|
| **Điều tra** (`InvestigationAgent`) | Vòng lặp tool-use thủ công | `quet_dau_hieu` (bộ dò luật), `tim_the_chieu_tro` (RAG BM25 + tag hồ sơ), `kiem_tra_link`, `kiem_tra_tai_khoan` (đối chiếu báo cáo cộng đồng), `xem_ho_so_nguoi_dung`, `ghi_bang_chung`, `ket_thuc_dieu_tra` (chọn câu hỏi dò) | Bằng chứng đã kiểm chứng + thẻ giống nhất + câu hỏi dò. Đọc được ảnh chụp màn hình |
| **Lời khuyên** (`AdviceWriter`) | 1 lần gọi, JSON có cấu trúc | — | Lời khuyên ngắn, lấy từ bước kiểm chứng của thẻ |
| **Giờ vàng** (`GoldenHourAgent`) | 1 lần gọi trích thông tin (đọc được biên lai) + mẫu cố định | — | Số tiền, giờ, tài khoản nhận, ngân hàng… → câu nói tổng đài, đơn trình báo, gói chứng cứ .zip |
| **Đóng vai kẻ lừa** (`DrillAgent`) | Hội thoại nhiều lượt theo kịch bản trong thẻ | — | Tin nhắn mô phỏng; cuối bài chạy lại bộ dò để chỉ dấu hiệu đã xuất hiện |
| **Cập nhật chiêu** (`CardCuratorAgent`) | 1 lần gọi, JSON có cấu trúc | Đọc trang trong danh sách cố định | Thẻ ở trạng thái **nháp**, người duyệt mới lên kho |
| **Hồ sơ** (`ProfileService`) | Code + RAG | — | Mức dễ bị nhắm, lý do, 3 chiêu dễ gặp |

## 4. API

```
POST /api/auth/guest | /register | /login        -> { token, user }
GET  /api/me                                       -> user, hạn mức, token đã dùng, hồ sơ
DELETE /api/me/data                                -> xoá lịch sử, hồ sơ
POST /api/profile                                  -> đánh giá cá nhân
GET  /api/cards?group=&forMe=                      -> kho chiêu (đã duyệt)
POST /api/checks            (SSE)                  -> các bước agent, rồi câu hỏi dò
POST /api/checks/{id}/answers                      -> kết quả: mức, điểm, dấu hiệu + câu trích, thẻ, lời khuyên
POST /api/recover                                  -> Giờ vàng: thông tin trích + 6 bước + văn bản soạn sẵn
GET  /api/recover/{id}/evidence.zip                -> gói chứng cứ
POST /api/drills | /api/drills/{id}/reply          -> diễn tập
POST /api/reports                                  -> báo cáo tài khoản/số/link lừa đảo (cộng đồng)
POST /api/admin/cards/draft | /{id}/publish        -> agent cập nhật chiêu + người duyệt
GET  /api/stats/ai                                 -> chi phí trung bình mỗi lượt (cho slide)
```

## 5. Thứ tự làm

1. Khung backend, CSDL, xác thực JWT (khách + email/mật khẩu), hạn mức.
2. Miền: bảng dấu hiệu, bộ chấm điểm, bộ dò luật, kho thẻ seed, RAG.
3. Lớp AI: client Claude + mock, agent điều tra, lời khuyên, Giờ vàng, diễn tập, cập nhật chiêu.
4. API + test (chấm điểm, câu trích, RAG, luồng API) + bộ eval 40 tin nhắn.
5. Frontend theo prototype, nối API, chat SSE.
6. Chạy thật đầu-cuối, README, ghi chú deploy AWS.

## 6. Ngoài phạm vi lần này

Bot Telegram, đăng nhập Google/Cognito (để giao diện, backend dùng email/mật khẩu + khách), số tổng đài ngân hàng (bảng để trống cho đội tự điền từ nguồn chính thức).
