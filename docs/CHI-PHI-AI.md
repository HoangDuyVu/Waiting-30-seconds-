# Chi phí AI: Sonnet 5.5 và Haiku 5.5

**Đây là ước tính, chưa đo thật.** Máy chưa có API key nên chưa gọi Claude lần nào. Kích thước prompt và công cụ lấy từ chính code; số token đổi từ số ký tự theo các giả định ghi ở cuối trang. Khi có key, chạy bộ đo (`.\gradlew.bat test -Peval -PevalProvider=anthropic`) và xem `GET /api/stats/ai` để có số thật.

## Giá (bảng giá chính thức trong tài liệu SDK)

| Model | Đầu vào / 1 triệu token | Đầu ra / 1 triệu token | Đọc cache |
|---|---|---|---|
| Opus 5.5 | 4 $ | 20 $ | 0,20 $ |
| Sonnet 5.5 | 2 $ | 10 $ | 0,10 $ |
| **Haiku 5.5** | **0,10 $** | **0,50 $** | khoảng 0,01 $ (giả định 0,1 lần giá đầu vào) |

Mặc định: agent điều tra chạy **Sonnet 5.5**, các agent nhẹ chạy **Haiku 5.5**. Không dùng Opus. Haiku rẻ hơn Sonnet **20 lần**. Tokenizer mới của Haiku 5.5 đếm cùng một đoạn văn nhiều hơn khoảng 30% token; đã tính vào bảng dưới.

## Một lượt kiểm tra tin nhắn tốn bao nhiêu

Một lượt gồm: agent điều tra (khoảng 4 vòng gọi công cụ) và agent viết lời khuyên. Nếu người dùng dán câu trả lời của người kia, thêm agent đánh giá phản ứng.

| Phần | Token (Haiku) | Ghi chú |
|---|---|---|
| Lệnh hệ thống + bảng dấu hiệu + 8 công cụ | khoảng 6.000 | Gửi lại mỗi vòng nhưng **được cache**: vòng đầu ghi cache, các vòng sau chỉ trả giá đọc cache |
| Lịch sử hội thoại trong vòng lặp | khoảng 5.600 | Tin nhắn + kết quả công cụ, lớn dần qua từng vòng |
| Đầu ra (suy nghĩ + gọi công cụ) | khoảng 2.000 | Phụ thuộc mức suy nghĩ (`AI_EFFORT`) |
| Agent lời khuyên | khoảng 1.400 vào, 400 ra | |
| **Tổng** | **khoảng 33.000 token**, trong đó khoảng 24.000 là đọc/ghi cache | |

| Cấu hình | Chi phí mỗi lượt | 100 $ được khoảng |
|---|---|---|
| Tất cả bằng **Haiku** | **khoảng 0,003 $** (0,3 xu) | **33.000 lượt** |
| **Agent điều tra bằng Sonnet, agent nhẹ bằng Haiku (mặc định)** | **khoảng 0,045 $** | **2.200 lượt** |
| Tất cả bằng Sonnet | khoảng 0,05 $ | 2.000 lượt |
| (Để so sánh) agent điều tra bằng Opus | khoảng 0,09 $ | 1.100 lượt |

Trả lời ngắn: **với Haiku, số token mỗi lượt khá nhiều (khoảng 33.000) nhưng tiền rất ít**, vì phần lớn là lệnh hệ thống lặp lại được cache và giá Haiku thấp. Với Sonnet, phần đắt nhất là token đầu ra (phần suy nghĩ).

## Các agent khác (Haiku)

| Agent | Mỗi lần | Ghi chú |
|---|---|---|
| Nhận báo cáo trong chat | khoảng 0,0003 $ | Chỉ gọi khi luật đoán tin nhắn là lời báo |
| Đánh giá phản ứng | khoảng 0,0004 $ | |
| Soạn trắc nghiệm | khoảng 0,0012 $ mỗi thẻ | Soạn một lần, lưu dùng chung: cả kho 23 thẻ khoảng 0,03 $ |
| Ca thực tế | khoảng 0,0003 $ | |
| Giờ vàng | khoảng 0,0006 $ | Ảnh biên lai tốn thêm token ảnh |
| Diễn tập | khoảng 0,0002 $ mỗi lượt nhắn | |
| Nghiên cứu (chạy bằng `AI_MODEL_RESEARCH`, mặc định Sonnet như `AI_MODEL`) | một lần mỗi ngày | Kết quả tìm web làm đầu vào lớn; phí tìm kiếm tính riêng theo bảng giá Anthropic |

## Cấu hình model theo nhóm agent

| Biến | Dùng cho | Mặc định |
|---|---|---|
| `AI_MODEL` | Agent điều tra | `claude-sonnet-5-5` |
| `AI_MODEL_FAST` | Lời khuyên, phản ứng, báo cáo, trắc nghiệm, ca thực tế, Giờ vàng, diễn tập | `claude-haiku-5-5` |
| `AI_MODEL_RESEARCH` | Nghiên cứu, biên tập thẻ | trống = như `AI_MODEL` (Sonnet) |

Dùng Haiku cho tất cả: `AI_MODEL=claude-haiku-5-5`. Khi agent nghiên cứu chạy trên Haiku, app tự dùng bản tìm web cơ bản (`web_search_20250305`), vì bản mới chỉ có trên Sonnet/Opus 5.x. Mặc định agent nghiên cứu chạy Sonnet nên dùng bản tìm web mới.

Chi phí lưu trong database giờ tính theo đúng giá của model ở từng lần gọi, kể cả phần ghi và đọc cache.

## Đổi sang Haiku có rủi ro gì

- Agent điều tra là vòng lặp nhiều bước, phải chọn công cụ và chép câu trích nguyên văn tiếng Việt. Haiku làm tốt việc trích xuất và phân loại, nhưng **cần chạy bộ đo 40 tin nhắn để so với Sonnet** trước khi dùng Haiku cho phần này.
- Các lớp an toàn không phụ thuộc model: câu trích bịa bị code loại, điểm do luật tính, dấu hiệu nặng từ bộ dò theo luật không bao giờ bị bỏ. Nếu Haiku bỏ sót, mức rủi ro vẫn không thấp hơn "Đáng ngờ" khi luật thấy dấu hiệu nặng.
- Chạy bộ đo với Haiku: khoảng 40 lượt × 0,003 $ ≈ 0,12 $. Với Sonnet (mặc định): khoảng 1,8 $.

## Đã làm để giảm token

- Giới hạn mỗi tin: 1.000 ký tự, 3 ảnh (mỗi ảnh thu nhỏ còn ≤ 1.568 px, khoảng 1.600 token); 20 tin mỗi phiên. Chi tiết: README, mục "Giới hạn khi chat".
- Nén ngữ cảnh trong phiên: tin cũ không gửi lại nguyên văn, chỉ một ghi chú do code viết, tổng ≤ 800 ký tự.
- Lệnh hệ thống được cache: các vòng sau chỉ trả giá đọc cache.
- Kết quả công cụ tìm thẻ (RAG) được cắt gọn (tối đa 3 bước, 3 câu nói, 220 ký tự cách kiểm chứng), vì kết quả này bị gửi lại ở mọi vòng sau.
- Agent nhẹ chạy mức suy nghĩ thấp (`low`) và trên Haiku.
- Agent điều tra tối đa 6 vòng (`AI_MAX_STEPS`); trắc nghiệm soạn một lần cho mỗi thẻ.

## Giả định của ước tính

- Tiếng Việt có dấu: khoảng 2,3 ký tự mỗi token với tokenizer của Sonnet/Opus; Haiku 5.5 nhiều hơn khoảng 30% (khoảng 1,8 ký tự mỗi token).
- Kích thước đo từ code ngày 28/11/2026: lệnh hệ thống của agent điều tra khoảng 7.000 ký tự (gồm quy tắc an toàn, bảng dấu hiệu, câu hỏi dò), mô tả 8 công cụ khoảng 3.000 ký tự.
- Agent điều tra chạy 4 vòng; mỗi vòng ra khoảng 500 token (Haiku) hoặc 600 token (Sonnet, mức suy nghĩ `medium`). Sonnet giá bằng nửa Opus; giả định Sonnet đếm token như Opus.
