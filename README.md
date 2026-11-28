# Dừng 30 Giây

Trợ lý AI giúp sinh viên **dừng lại 30 giây trước khi chuyển tiền cho người lạ**, và hướng dẫn từng bước nếu đã lỡ chuyển. Bài dự thi MoMo Tech Contest 2026 (chủ đề Chống lừa đảo + Trợ lý AI).

Nhân vật dẫn chuyện: mèo **Tofu** (lấy từ dự án Tofu Lingo của đội), đeo khăn vàng: "chú mèo canh giờ vàng".

## Chạy thử trên máy

Cần: JDK 21, Node 22+.

```powershell
cd backend; .\gradlew.bat bootRun
```

```powershell
cd frontend; npm install; npm run dev
```

Mở http://localhost:5180 (backend ở cổng 8787, Vite tự chuyển `/api` sang backend).

- **Không có API key:** app vẫn chạy hết luồng bằng **bộ dò dự phòng theo luật** (`AI_PROVIDER=auto` → `mock`). Trong chat có dòng "Đang chạy bộ dò dự phòng".
- **Bật Claude:** đặt `ANTHROPIC_API_KEY` trước khi chạy backend. Model mặc định `claude-opus-5-5` (đổi bằng `AI_MODEL`), độ sâu suy nghĩ `AI_EFFORT=medium`.
- **Claude qua Amazon Bedrock** (tính tiền vào tài khoản AWS được tài trợ): `AI_PROVIDER=bedrock`, `AWS_REGION=...`, cùng thông tin đăng nhập AWS mặc định (IAM role của máy chủ). Cần bật quyền dùng model Claude trong Bedrock cho tài khoản.

Tài khoản quản trị (duyệt thẻ chiêu trò): đăng ký bằng email trong `ADMIN_EMAILS` (mặc định `admin@dung30s.app`).

## Sản phẩm gồm

| Màn | Có gì |
|---|---|
| Đăng nhập | Email + mật khẩu, hoặc **dùng thử không cần tài khoản** (3 lượt/ngày). Khách đăng ký sau vẫn giữ dữ liệu |
| Làm quen 5 câu | Vai trò, nơi ở, kênh chat, từng bị lừa chưa, đang quan tâm gì → **hồ sơ "mức dễ bị nhắm"** + 3 chiêu dễ gặp |
| Trang chủ | **Nuôi Tofu**: mèo con lớn dần theo kinh nghiệm (KN), bong bóng chat trên đầu nhắc bài hôm nay, chiêu mới, bài chưa đọc. **Bài hôm nay x2 KN**, kiểm tra tin nhắn, 4 lối tắt, lời hứa 30 giây, "Dành cho bạn", **Lỡ bị lừa thì làm gì** (4 bài hướng dẫn) |
| **Kiểm tra = chat với Tofu** | Dán tin nhắn hoặc **ảnh chụp màn hình** → các bước của agent hiện trực tiếp → câu hỏi dò bằng nút trả lời nhanh → thẻ kết quả trong chat. **Báo số lừa ngay trong chat** ("báo giúp số 09xx này lừa mình"): Tofu tự lưu, mỗi mục có nút **Hoàn tác**. Tin đáng ngờ có nút báo nhanh số/link trong đó |
| Kết quả | Mức rủi ro, giống chiêu nào, từng dấu hiệu **kèm câu trích nguyên văn**, cách kiểm chứng, gửi người thân |
| Chiêu mới | Kho 22 thẻ chiêu trò: lọc theo nhóm, tìm kiếm, "Dành cho bạn". Đọc xong → **5 câu trắc nghiệm** → tích **Hoàn thành** + KN cho Tofu |
| Giờ vàng | AI đọc biên lai/lời kể → 6 bước, câu nói với tổng đài soạn sẵn, **đơn trình báo nháp**, **gói chứng cứ .zip** |
| Diễn tập | AI đóng vai kẻ lừa theo kịch bản đã công khai, cuối bài chỉ ra dấu hiệu |
| Tài khoản | Lượt AI hôm nay, token tháng này, lịch sử (chỉ kết quả), báo số điện thoại/STK/link lừa (dán cả đoạn chat, Tofu tự tìm, tick chọn rồi báo; danh sách "Bạn đã báo" có hoàn tác), xóa dữ liệu, đăng xuất |

## Phần AI (điểm chính)

Chi tiết: [docs/KE-HOACH-CODE.md](docs/KE-HOACH-CODE.md).

**1. Agent điều tra** (`backend/.../ai/InvestigationAgent.kt`): vòng lặp tool-use trên Claude Messages API, tối đa 6 lượt. Claude tự chọn công cụ; code của mình chạy công cụ trên dữ liệu của mình:

| Công cụ | Dữ liệu |
|---|---|
| `ghi_noi_dung_anh` | Chép chữ từ ảnh chụp màn hình (Claude đọc ảnh) |
| `quet_dau_hieu` | Bộ dò theo luật (regex tiếng Việt, gõ có dấu hoặc không dấu) |
| `tim_the_chieu_tro` | **RAG** trên kho thẻ chiêu trò của đội |
| `kiem_tra_link` | Rút gọn, đuôi lạ, giả tên ngân hàng/MoMo… so với danh sách tên miền chính thức |
| `kiem_tra_tai_khoan` | Báo cáo lừa đảo của cộng đồng (dữ liệu người dùng góp) |
| `xem_ho_so_nguoi_dung` | **Dữ liệu của chính người dùng**: hồ sơ 5 câu + kết quả các lần trước |
| `ghi_bang_chung` | Ghi dấu hiệu + câu trích. **Code kiểm tra câu trích có thật trong tin nhắn**; câu bịa bị từ chối |
| `ket_thuc_dieu_tra` | Chọn thẻ giống nhất và tối đa 3 câu hỏi dò còn thiếu |

**2. AI tìm bằng chứng, code chấm điểm.** `RiskScorer` tính mức theo bảng dấu hiệu A/B/C của kế hoạch (A → Rất nguy hiểm; B=3, C=1 điểm). Cùng bằng chứng luôn ra cùng kết quả. Không bao giờ có mức "an toàn".

**3. Lưới an toàn:** nếu bộ dò luật thấy dấu hiệu nhóm A mà AI không xác nhận, kết quả không bao giờ thấp hơn "Đáng ngờ".

**4. Chống thao túng:** tin nhắn bọc trong `<tin_nhan>`, system prompt nói rõ đó là dữ liệu; agent chỉ có công cụ đọc; điểm do code tính; câu trích phải có thật.

**5. RAG** (`CardRetriever`): BM25 trên âm tiết bỏ dấu + cặp âm tiết + từ có dấu, cộng điểm khi thẻ trùng dấu hiệu đã thấy và trùng nhóm người dùng (từ hồ sơ). Không cần dịch vụ embedding: chạy offline, miễn phí; kho nhỏ và được duyệt.

**6. Các agent khác:** lời khuyên (structured output, bám bước kiểm chứng của thẻ), Giờ vàng (trích thông tin có cấu trúc, đọc biên lai), đóng vai kẻ lừa (diễn tập), cập nhật chiêu (đọc bài cảnh báo trong danh sách nguồn cố định → thẻ **nháp**, người duyệt mới đăng).

**7. Agent soạn trắc nghiệm** (`QuizAgent`): Claude soạn 5 câu chỉ từ nội dung thẻ, mỗi câu kèm **dẫn chứng chép từ bài**; code loại câu dẫn chứng không có trong bài, lựa chọn trùng, chỉ số sai, rồi trộn vị trí đáp án. Thiếu câu thì bù bằng bộ soạn theo mẫu (`RuleQuiz`, lấy đáp án đúng từ chính thẻ). Soạn một lần mỗi thẻ, lưu lại dùng chung. Bài "Lỡ bị lừa" do đội viết tay cả câu hỏi. **Server chấm điểm** (client chỉ gửi lựa chọn), nên không gửi điểm giả để lấy KN được.

**8. Agent nhận báo cáo** (`ReportAgent`): luật rẻ đoán ý định trước (không tốn token cho tin nhắn thường); nếu là lời báo cáo, Claude xác nhận và liệt kê từng số điện thoại / STK (kèm ngân hàng) / link, **phân biệt của kẻ lừa với STK của chính người dùng hoặc tổng đài**. Code chỉ giữ giá trị có thật trong tin nhắn và đúng định dạng, rồi lưu; người dùng hoàn tác được từng mục. Không có Claude: bộ trích offline (`ReportExtractor`) dựa vào chữ xung quanh ("stk", tên ngân hàng → tài khoản; "sđt", "gọi" → điện thoại).

**9. Tofu thú nuôi** (`PetService`): KN = 10 × số câu đúng, chỉ tính phần vượt điểm cao nhất trước đó (làm lại không cày được); **bài hôm nay x2**; mỗi lượt kiểm tra +5. 5 giai đoạn: Mèo con → Mèo nhỡ → Mèo lớn → Mèo canh gác → Hộ vệ Tofu (nơ → khăn vàng → huy hiệu → vương miện). Bong bóng nhắc việc do code tạo từ dữ liệu của người dùng.

**10. Đếm token và chi phí:** mỗi lần gọi model ghi token; trang Tài khoản và `GET /api/stats/ai` hiện token và chi phí trung bình mỗi lượt. Hạn mức theo ngày chống spam.

Không có API key hoặc model từ chối/lỗi → mọi agent tự chuyển sang đường dự phòng theo luật, người dùng vẫn nhận kết quả.

## Đo lường

`backend/src/test/resources/eval/cases.json`: 20 tin lừa đảo (dựng lại từ kịch bản đã được cảnh báo công khai) + 20 tin bình thường dễ nhầm.

```powershell
cd backend; .\gradlew.bat test -Peval
```

Với Claude: đặt `ANTHROPIC_API_KEY` rồi thêm `-PevalProvider=anthropic` (tốn token). Báo cáo ở `backend/build/eval/report.md`.

Kết quả hiện tại, **bộ dò dự phòng** (chưa chạy với Claude):

| Chỉ số | Chỉ đoạn chat | + câu hỏi dò |
|---|---|---|
| Vụ lừa được xếp "Đáng ngờ" trở lên | 100% | 100% |
| Vụ lừa xếp "Rất nguy hiểm" | 75% | 100% |
| **Vụ lừa bị bỏ sót** | 0% | 0% |
| Tin bình thường bị báo nhầm | 0% | 15% |

Lưu ý trung thực: luật đã được chỉnh trên chính bộ này, nên số liệu đang lạc quan. Cần thêm một bộ **giữ riêng** (tin nhắn thật bạn học gửi, đã xin phép) để đo lại trước khi đưa lên slide.

## Quyền riêng tư

- Nội dung tin nhắn **không lưu vào cơ sở dữ liệu**; chỉ giữ trong bộ nhớ tối đa 30 phút giữa hai bước kiểm tra. Hồ sơ Giờ vàng giữ tối đa 2 giờ để tải gói chứng cứ.
- Lịch sử chỉ lưu: mức rủi ro, mã dấu hiệu, nhóm chiêu, thời gian, số token.
- Số điện thoại/số tài khoản được che trong log (`Redact`). Người dùng xóa được toàn bộ dữ liệu của mình.
- Khi dùng Claude, nội dung tin nhắn được gửi tới Anthropic (hoặc Bedrock) để phân tích.

## Còn phải làm (đội)

- Gắn link nguồn gốc cho các thẻ đang ghi "cần gắn link gốc"; nhập thêm thẻ.
- Điền số tổng đài ngân hàng từ trang chính thức (bảng `hotlines` đang để trống có chủ đích: AI không được tự sinh số).
- Chạy bộ đo với Claude, thử với bạn học thật, chỉnh trọng số.
- Đối chiếu mẫu đơn trình báo với mẫu của cơ quan công an.
- Bot Telegram, đăng nhập Google (Cognito) chưa làm.

## Deploy lên AWS (gói 20$)

Xem [docs/DEPLOY-AWS.md](docs/DEPLOY-AWS.md).

## Công nghệ và tài sản

- Backend: Kotlin 2.4, Spring Boot 4.1 (Web MVC, Data JPA, Flyway, Security + JWT), H2/PostgreSQL, SDK Java chính thức của Anthropic (`anthropic-java`, `anthropic-java-bedrock`).
- Frontend: React 19, TypeScript, Vite 8, Tailwind CSS 4, zustand, lucide-react.
- Mèo Tofu: tài sản tự vẽ của đội (dự án Tofu Lingo). Icon kiểu MoMo: tự vẽ bằng SVG. Không dùng logo hay tài sản của MoMo.
- Công cụ AI đã dùng khi làm bài: Claude Code (viết code, thiết kế giao diện); Claude (Anthropic API) trong sản phẩm.
