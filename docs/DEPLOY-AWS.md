# Deploy lên AWS với 20$

Mục tiêu: chạy liên tục từ khi nộp (3/12) tới hết chung kết (11/12), khoảng 2 tuần. Ngân sách 20$ tín dụng AWS (tài khoản Hackathon, vùng Sydney `ap-southeast-2`).

## Phương án khuyên dùng: 1 máy EC2 nhỏ + Docker

| Thứ | Chọn | Chi phí ước tính 2 tuần |
|---|---|---|
| Máy | EC2 `t4g.small` (2 vCPU ARM, 2 GB RAM) hoặc `t3.small` | khoảng 7-9$ (tra lại giá Sydney trên trang AWS) |
| Ổ đĩa | gp3 10 GB | dưới 1$ |
| CSDL | H2 dạng file trong volume Docker (đủ cho demo); muốn chắc hơn thì RDS PostgreSQL `db.t4g.micro` | 0$ / khoảng 6$ |
| HTTPS | Caddy làm reverse proxy, tự xin chứng chỉ Let's Encrypt cho tên miền | 0$ |

Không dùng NAT Gateway hay Load Balancer: hai thứ này ăn hết 20$ rất nhanh.

Kiểm tra trước: tài khoản Hackathon có quyền tạo EC2 không (trang Console cho thấy một số quyền bị chặn, ví dụ Cost Management). Nếu không, dùng Lightsail (gói 1 GB RAM) với cùng các bước Docker.

## Các bước

1. Tạo EC2 Amazon Linux 2023, mở cổng 80 và 443 (Security Group). Gắn IAM role nếu dùng Bedrock.
2. Cài Docker: `sudo dnf install -y docker && sudo systemctl enable --now docker`.
3. Đưa mã nguồn lên máy (git clone hoặc scp), rồi build:
   ```bash
   docker build -t dung30s .
   docker run -d --restart unless-stopped --name dung30s -p 8787:8787 \
     -v dung30s-data:/app/data \
     -e JWT_SECRET="$(openssl rand -hex 32)" \
     -e ANTHROPIC_API_KEY=... \
     -e ADMIN_EMAILS=email-quan-tri-cua-doi@example.com \
     -e QUOTA_GUEST=3 -e QUOTA_USER=20 \
     -e CORS_ORIGINS=https://ten-mien-cua-ban \
     dung30s
   ```
   Ảnh Docker bật `PUBLIC_DEPLOY=true`: app **không khởi động** nếu thiếu `JWT_SECRET` riêng (ít nhất 32 ký tự) hoặc `ADMIN_EMAILS` riêng, vì giá trị mặc định đã công khai trên GitHub. Đăng ký tài khoản admin ngay sau khi app chạy: email chưa được xác minh, ai đăng ký email đó trước sẽ thành admin.

   Muốn dùng Claude qua Bedrock thay cho API key: `-e AI_PROVIDER=bedrock -e AWS_REGION=ap-southeast-2`, và IAM role của máy cần quyền gọi model Claude trên Bedrock (kiểm tra model có ở vùng này không).
4. Caddy trước app:
   ```
   ten-mien-cua-ban {
     reverse_proxy localhost:8787 {
       flush_interval -1
     }
   }
   ```
   `flush_interval -1` để luồng SSE (các bước của agent) không bị dồn lại.
5. Kiểm tra: `curl https://ten-mien-cua-ban/actuator/health`, rồi chạy `python backend/scripts/smoke.py https://ten-mien-cua-ban`.

## Giữ chi phí AI trong tầm

- Hạn mức mặc định: khách 3 lượt/ngày, tài khoản 20 lượt/ngày (`QUOTA_GUEST`, `QUOTA_USER`).
- Một lượt kiểm tra gồm vài lần gọi model. Xem chi phí thật ở `GET /api/stats/ai` sau khi chạy bộ đo với Claude, rồi chỉnh `AI_EFFORT` (low/medium) và hạn mức.
- Đặt cảnh báo ngân sách (AWS Budgets) ở 15$ nếu tài khoản cho phép.
