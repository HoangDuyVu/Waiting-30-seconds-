# Video giới thiệu (≤ 3 phút, MP4)

Video nộp MoMo Tech Contest: quay **sản phẩm đang chạy thật** trên https://30s.tofulingo.com, dựng bằng code
(cùng cách làm video promo của Tofu Lingo), lời thuyết minh tiếng Việt bằng giọng AI VieNeu.

| File | Việc |
|---|---|
| `clips.mjs` | Các đoạn quay trên web thật: đăng nhập dùng thử, trang chủ, chat Tofu (AI thật), báo số lừa (rồi hoàn tác), bài học + trắc nghiệm, Lướt tin, diễn tập chat, cuộc gọi giả, Giờ vàng, demo chuyển tiền; với tài khoản quản trị: chạy agent nghiên cứu (`research`), đăng thẻ nháp (`approve`, `CARD=`), thử thẻ vừa đăng (`tryit`, `MSG=`) |
| `rec.mjs` | Quay một đoạn: Edge ở khung điện thoại 430×932, ghi từng khung hình (CDP screencast) và vị trí chạm. `node rec.mjs <đoạn> [--fresh]` |
| `signin.mjs` | Mở Edge khung điện thoại để người quay tự đăng nhập tài khoản quản trị (không nhập mật khẩu hộ); các đoạn quản trị quay với `--profile=admin` |
| `sheet.mjs` | Ảnh xem nhanh một đoạn đã quay |
| `script.json` | Lời thuyết minh, mỗi câu gắn một cảnh |
| `voice.py` | Đọc lời bằng VieNeu (giọng Hải Đăng), Whisper kiểm tra từng câu; ra `out/demo/voice.wav` + `timing.json` |
| `video.src.html` | Trang dựng: điện thoại chạy footage thật, minh hoạ bên phải, phụ đề, nhạc nền tổng hợp |
| `build.mjs`, `render.mjs` | Ghép thành `out/demo.html`, rồi xuất MP4 1920×1080 |

```powershell
cd video; npm install
node rec.mjs login --fresh; node rec.mjs home; node rec.mjs check   # ... các đoạn còn lại trong clips.mjs
$env:PYTHONUTF8=1; C:\HCMUS\English\shorts\.venv\Scripts\python voice.py script.json   # môi trường VieNeu của Tofu Lingo shorts
node build.mjs
node render.mjs out/demo.html out/dung30s-demo.mp4 30 2 6
```

Đoạn báo số dùng số giả `0900 000 111` và được hoàn tác ngay sau khi quay. Đoạn chat Tofu và Giờ vàng gọi AI thật (vài lượt). Đoạn `research` chạy agent nghiên cứu thật (khoảng 0,1 USD mỗi lượt, tối đa 4 lượt mỗi ngày); `approve` đăng thật một thẻ lên kho.
