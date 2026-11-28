# Nguồn dữ liệu của kho chiêu trò (RAG)

Mỗi thẻ trong `backend/src/main/resources/data/cards.json` được đối chiếu với bài cảnh báo gốc. Ngày kiểm tra: **28/11/2026**: mở từng link, xác nhận tiêu đề, ngày đăng, cơ quan cảnh báo và nội dung khớp với thẻ.

Nguyên tắc biên tập:

- **Cách kiểm chứng** trong thẻ chỉ nói điều mà bài nguồn nói, có ghi tên cơ quan trong ngoặc.
- Câu nào không tìm được nguồn thì bỏ. Ví dụ: đã bỏ "Hải quan không thu phí qua tài khoản cá nhân", "kiểm tra giấy phép trên trang Ngân hàng Nhà nước", và phần "giả cán bộ thuế" (chưa có bài cảnh báo được kiểm chứng).
- **Câu thử phản ứng** dựa trên các cách xác minh mà nguồn khuyến cáo: gặp trực tiếp, gọi lại qua kênh chính thức, gọi số điện thoại thường, hỏi chuyện chỉ hai người biết (gọi video thấy mặt chưa đủ vì có deepfake), nhận hàng rồi trả tiền.
- Không thẻ nào chứa số tổng đài do AI tạo ra.

Tổng: **23 thẻ, 30 nguồn, 45 câu thử phản ứng.**

## Giả danh công an, đòi chuyển vào "tài khoản tạm giữ"
`gia-danh-cong-an-tai-khoan-tam-giu` · nhóm Giả danh cơ quan

- Công an TP.HCM (qua HTV), [Thủ đoạn giả danh công an, cáo buộc rửa tiền vẫn khiến nhiều người mất tài sản lớn](https://htv.vn/thu-doan-gia-danh-cong-an-cao-buoc-rua-tien-van-khien-nhieu-nguoi-mat-tai-san-lon-222261120110900982.htm), 20/11/2026
- Công an tỉnh Cao Bằng (qua Báo Nhân Dân), [Mạo danh công an yêu cầu người dân chuyển tiền](https://nhandan.vn/mao-danh-cong-an-yeu-cau-nguoi-dan-chuyen-tien-post775677.html), 03/10/2023
- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Giả danh cơ quan công an, viện kiểm sát, tòa án gọi điện lừa đảo](https://special.nhandan.vn/gia-danh-co-quan-cong-an-vien-kiem-soat-goi-dien-lua-dao/index.html), không ghi ngày

**Kiểm chứng:** Cúp máy và đến thẳng trụ sở công an gần nhất. Công an TP.HCM khẳng định cơ quan công an không làm việc, điều tra hay lấy lời khai qua điện thoại và ứng dụng gọi video, không yêu cầu chuyển tiền để "chứng minh vô tội".

**Thử phản ứng:**
- "Tôi sẽ đến trụ sở công an phường để làm việc trực tiếp." Nếu là lừa đảo: Cấm bạn đến, bảo phải giải quyết qua điện thoại, dọa bắt ngay.
- "Anh gửi giấy triệu tập về địa chỉ nhà tôi nhé." Nếu là lừa đảo: Chỉ gửi ảnh "lệnh bắt" qua Zalo hoặc đường link.
- "Tôi sẽ nói chuyện này với gia đình trước." Nếu là lừa đảo: Bắt giữ bí mật vì là "bí mật điều tra".

## "Bắt cóc online": dọa sinh viên ra khách sạn ở một mình
`bat-coc-online` · nhóm Giả danh cơ quan

- Bộ Giáo dục và Đào tạo, dẫn Cục Cảnh sát hình sự (qua Tiền Phong), [Bộ GD&ĐT cảnh báo thủ đoạn dụ dỗ, bắt cóc online](https://tienphong.vn/bo-gd-dt-canh-bao-thu-doan-du-do-bat-coc-online-post1768725.html), 12/08/2025
- Công an TP Hà Nội (qua Báo Nhân Dân), [Công an Hà Nội giải cứu sinh viên đại học mắc bẫy "bắt cóc online"](https://nhandan.vn/ocop/cong-an-ha-noi-giai-cuu-sinh-vien-dai-hoc-mac-bay-bat-coc-online-post908931.html), 18/09/2025
- Công an TP.HCM (qua HTV), [Thủ đoạn giả danh công an, cáo buộc rửa tiền vẫn khiến nhiều người mất tài sản lớn](https://htv.vn/thu-doan-gia-danh-cong-an-cao-buoc-rua-tien-van-khien-nhieu-nguoi-mat-tai-san-lon-222261120110900982.htm), 20/11/2026

**Kiểm chứng:** Gọi ngay cho bố mẹ, thầy cô. Công an TP.HCM khẳng định cơ quan công an không yêu cầu tự cách ly, thuê khách sạn hay cắt liên lạc với gia đình.

**Thử phản ứng:**
- "Em sẽ gọi cho bố mẹ trước đã." Nếu là lừa đảo: Cấm liên lạc với gia đình, dọa đi tù.
- "Em sẽ ra công an phường gần nhà để làm việc trực tiếp." Nếu là lừa đảo: Bắt ở yên trong phòng, chỉ nói chuyện qua video.

## Tuyển gia sư online, phát sinh phí và khoản vay
`gia-su-online-phi-ho-so` · nhóm Việc làm

- Phòng An ninh mạng, Công an TP Đà Nẵng (qua Luật sư Việt Nam), [Cảnh báo sinh viên sập bẫy tuyển gia sư online, mắc nợ khoản vay lãi suất cao](https://lsvn.vn/canh-bao-sinh-vien-sap-bay-tuyen-gia-su-online-mac-no-khoan-vay-lai-suat-cao-a180702.html), 14/10/2026

**Kiểm chứng:** Không chuyển tiền trước dưới bất kỳ lý do nào (phí hồ sơ, xác minh, nhận việc, giữ chỗ, tạm ứng); không đưa OTP, mật khẩu, ảnh CCCD cho người tuyển dụng chưa được xác minh (Công an TP Đà Nẵng).

**Thử phản ứng:**
- "Em muốn gặp phụ huynh trực tiếp trước buổi dạy đầu ạ." Nếu là lừa đảo: Từ chối gặp, viện cớ bận hoặc ở xa.
- "Phí nhận lớp em xin trừ vào lương sau buổi đầu được không ạ?" Nếu là lừa đảo: Bắt chuyển ngay mới giữ lớp.
- "Cho em địa chỉ trung tâm, em qua làm hồ sơ trực tiếp." Nếu là lừa đảo: Không có địa chỉ, chỉ làm qua app hoặc link.

## Việc nhẹ lương cao: nạp tiền làm nhiệm vụ
`viec-nhe-luong-cao-nhiem-vu` · nhóm Việc làm

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo tuyển dụng cộng tác viên online](https://special.nhandan.vn/lua-dao-tuyen-cong-tac-vien-online/index.html), không ghi ngày

**Kiểm chứng:** Việc thật không bắt nộp tiền tạm ứng trước. Kiểm tra thông tin công ty, người tuyển dụng; đòi hợp đồng rõ ràng; tìm phản hồi của người từng tham gia (Cục An toàn thông tin).

**Thử phản ứng:**
- "Mình làm thử mà không nạp tiền trước được không?" Nếu là lừa đảo: Bắt nạp mới giao nhiệm vụ.
- "Cho mình tên công ty và mã số thuế để mình tra." Nếu là lừa đảo: Né tránh, chỉ nói "bên sàn lớn", không có giấy tờ.

## Vay nhanh không thế chấp, đòi phí giải ngân trước
`vay-nhanh-phi-giai-ngan` · nhóm Vay tiền

- Chương trình Cảnh giác 24/7 (VTV) và GPBank (qua Luật sư Việt Nam), [Cảnh giác bẫy vay tiền trên ứng dụng giả mạo: Chưa nhận được tiền, đã mất hàng triệu đồng](https://lsvn.vn/canh-giac-bay-vay-tien-tren-ung-dung-gia-mao-chua-nhan-duoc-tien-da-mat-hang-trieu-dong-a181632.html), 27/10/2026

**Kiểm chứng:** Ngân hàng không bao giờ yêu cầu đóng phí đặt cọc, phí hồ sơ, phí kích hoạt trước. Liên hệ tổng đài chính thức hoặc đến chi nhánh để xác minh trước khi giao dịch (GPBank, chương trình Cảnh giác 24/7 của VTV).

**Thử phản ứng:**
- "Phí gì cũng trừ thẳng vào khoản vay giúp mình nhé." Nếu là lừa đảo: Bắt chuyển trước vào tài khoản cá nhân.
- "Mình sẽ đến chi nhánh để ký hợp đồng." Nếu là lừa đảo: Không có chi nhánh, chỉ làm qua Zalo.

## App vay "tín dụng đen": vay ít, đòi nhiều, bêu riếu danh bạ
`app-tin-dung-den` · nhóm Vay tiền

- Bộ Công an (qua Báo Hà Tĩnh, theo VOV), [Bộ Công an cảnh báo về biến tướng ứng dụng vay tiền trực tuyến](https://baohatinh.vn/bo-cong-an-canh-bao-ve-bien-tuong-ung-dung-vay-tien-truc-tuyen-post195049.html), 09/07/2020

**Kiểm chứng:** Trước khi vay, tra tên công ty, mã số doanh nghiệp, địa chỉ, lãi suất, mẫu hợp đồng. Bị đe dọa, bêu riếu thì làm đơn tố cáo gửi công an kèm bằng chứng (Bộ Công an).

**Thử phản ứng:**
- "Cho mình xem hợp đồng, lãi suất và tên công ty trước khi cài app." Nếu là lừa đảo: Không đưa được, chỉ gửi link tải app.

## Sàn đầu tư, tiền ảo hứa lãi 30%/tháng
`san-dau-tu-lai-cao` · nhóm Đầu tư

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo đầu tư chứng khoán quốc tế, tiền ảo](https://special.nhandan.vn/lua-dao-dau-tu-chung-khoan-quoc-te-tien-ao/index.html), không ghi ngày

**Kiểm chứng:** Sàn hứa lợi nhuận quá cao, không công khai thông tin công ty và giấy phép, đòi phí đăng ký hay ký quỹ trước là dấu hiệu lừa đảo (Cục An toàn thông tin).

**Thử phản ứng:**
- "Cho mình giấy phép của sàn và tên công ty quản lý để mình tra." Nếu là lừa đảo: Nói sàn quốc tế không cần giấy phép, né tránh.
- "Mình rút hết số đang có rồi mới nạp thêm." Nếu là lừa đảo: Bắt nạp thêm, đóng phí hoặc thuế mới cho rút.

## Làm quen qua mạng rồi rủ đầu tư
`lam-quen-ru-dau-tu` · nhóm Tình cảm

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo tình cảm](https://special.nhandan.vn/lua-dao-tinh-cam/index.html), không ghi ngày

**Kiểm chứng:** Xác minh người mới quen: hỏi địa chỉ, số điện thoại, gặp trực tiếp nếu có thể; không chuyển tiền hay cung cấp thông tin nhạy cảm (Cục An toàn thông tin).

**Thử phản ứng:**
- "Mình gặp nhau ngoài đời rồi hãy nói chuyện đầu tư nhé." Nếu là lừa đảo: Luôn bận, đang ở nước ngoài, né gặp mặt.
- "Gọi điện thoại thường cho mình được không?" Nếu là lừa đảo: Né gọi, chỉ nhắn tin.

## Nhận quà từ nước ngoài, phải đóng phí hải quan
`nhan-qua-nuoc-ngoai` · nhóm Tình cảm

- Công an xã Hạ Hòa, Phú Thọ (qua Báo Văn Hóa), [Suýt bị lừa chuyển 25 triệu đồng để nhận quà từ nước ngoài](https://baovanhoa.vn/doi-song/suyt-bi-lua-chuyen-25-trieu-dong-de-nhan-qua-tu-nuoc-ngoai-260325.html), 28/08/2026
- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo tình cảm (gửi bưu kiện, bắt đóng thuế)](https://special.nhandan.vn/lua-dao-tinh-cam/index.html), không ghi ngày

**Kiểm chứng:** Không chuyển tiền cho người lạ khi chưa xác minh rõ danh tính và nguồn gốc thông tin; lưu tin nhắn và báo công an (Công an xã Hạ Hòa, Phú Thọ).

**Thử phản ứng:**
- "Tôi không nhận quà, gửi trả lại người gửi giúp tôi." Nếu là lừa đảo: Dọa phạt, dọa bị điều tra nếu không đóng phí.
- "Tôi sẽ đến trực tiếp cơ quan hải quan để làm thủ tục." Nếu là lừa đảo: Bắt chuyển khoản ngay, không cho đến.

## Shop online đòi cọc 100% rồi chặn liên lạc
`shop-online-coc-100` · nhóm Mua bán

- Công an TP Hải Phòng (qua Báo Pháp luật), [Mất tiền oan vì chuyển cọc mua hàng online](https://baophapluat.vn/mat-tien-oan-vi-chuyen-coc-mua-hang-online-post495160.html), 13/11/2023

**Kiểm chứng:** Chọn nhận hàng rồi trả tiền, hoặc mua qua sàn có bảo vệ người mua. Gặp dấu hiệu lừa thì báo ngay công an gần nhất (Công an TP Hải Phòng).

**Thử phản ứng:**
- "Mình nhận hàng, kiểm tra rồi trả tiền (COD) được không?" Nếu là lừa đảo: Từ chối COD, bắt cọc trước.
- "Mình đặt qua gian hàng của shop trên sàn nhé." Nếu là lừa đảo: Không có gian hàng, chỉ nhận chuyển khoản.

## Khách giả đặt hàng, gửi link "nhận tiền"
`khach-gia-link-nhan-tien` · nhóm Mua bán

- Bộ Công an (qua Thời báo Tài chính Việt Nam, theo Chinhphu.vn), [Bộ Công an cảnh báo về thủ đoạn lừa đảo mới](https://thoibaotaichinhvietnam.vn/bo-cong-an-canh-bao-ve-thu-doan-lua-dao-moi-67106.html), 05/06/2020

**Kiểm chứng:** Nhận tiền không bao giờ cần OTP. Không đưa OTP cho ai; chỉ giao dịch trên website, ứng dụng chính thức của ngân hàng (Bộ Công an).

**Thử phản ứng:**
- "Bạn chuyển thẳng vào số tài khoản của mình, mình kiểm tra trong app ngân hàng." Nếu là lừa đảo: Cứ bắt bấm link, nhập OTP để "nhận tiền".

## Shipper giả báo đơn hàng, đòi chuyển phí
`shipper-gia-don-hang` · nhóm Mua bán

- Báo Nhân Dân, [Cảnh giác lừa đảo từ shipper giả](https://nhandan.vn/canh-giac-lua-dao-tu-shipper-gia-post829776.html), 10/09/2024

**Kiểm chứng:** Xác nhận đơn qua kênh chính thức (app mua sắm, cửa hàng). Thận trọng khi bị đòi trả tiền trước khi mở hàng; bạn có quyền từ chối nhận (Báo Nhân Dân).

**Thử phản ứng:**
- "Đơn mã gì, của shop nào? Mình kiểm tra trong app đã." Nếu là lừa đảo: Không nói được, giục chuyển ngay.
- "Mình nhận hàng, mở ra kiểm tra rồi mới trả." Nếu là lừa đảo: Bắt trả trước, nói đang vội.

## Giả người thân gặp nạn, cần tiền gấp
`gia-nguoi-than-gap-nan` · nhóm Giả người quen

- Bộ Công an (qua Znews), [Bộ Công an cảnh báo thủ đoạn gọi điện lừa đảo 'con đang cấp cứu'](https://znews.vn/bo-cong-an-canh-bao-thu-doan-goi-dien-lua-dao-con-dang-cap-cuu-post1412199.html), 15/03/2023

**Kiểm chứng:** Bình tĩnh, gọi ngay người thân, giáo viên chủ nhiệm hoặc bệnh viện để kiểm tra; không đưa số tài khoản, OTP cho người lạ (Bộ Công an).

**Thử phản ứng:**
- "Cho tôi tên bệnh viện và khoa, tôi gọi thẳng bệnh viện." Nếu là lừa đảo: Không cho, giục chuyển gấp.
- "Tôi gọi giáo viên chủ nhiệm rồi gọi lại anh." Nếu là lừa đảo: Cố giữ máy, không cho bạn gọi ai.

## Tài khoản bạn bè bị chiếm, nhắn vay tiền
`chiem-zalo-vay-tien` · nhóm Giả người quen

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Đánh cắp tài khoản mạng xã hội, nhắn tin lừa đảo](https://special.nhandan.vn/danh-cap-tai-khoan-mang-xa-hoi-nhan-tin-lua-dao/index.html), không ghi ngày
- Báo Tuổi Trẻ, trích chuyên gia an ninh mạng, [Cuộc gọi video giờ thấy mặt cũng chưa chắc... chính chủ](https://tuoitre.vn/cuoc-goi-video-gio-thay-mat-cung-chua-chac-chinh-chu-20230326223502987.htm), 27/03/2023

**Kiểm chứng:** Liên hệ lại bằng kênh khác (số điện thoại đã lưu), hỏi chuyện chỉ hai người biết. Gọi video thấy mặt cũng chưa chắc là chính chủ vì có deepfake.

**Thử phản ứng:**
- "Gọi điện thoại thường cho mình nhé." Nếu là lừa đảo: Né gọi số thường; gọi video vài giây rồi tắt vì "sóng yếu".
- "Lần cuối tụi mình gặp nhau ở đâu nhỉ?" Nếu là lừa đảo: Trả lời sai hoặc lảng tránh.
- "Mình chỉ chuyển vào tài khoản đứng tên bạn thôi nhé." Nếu là lừa đảo: Đưa tài khoản tên người khác.

## Giả nhân viên ngân hàng đòi OTP để "nâng hạn mức"
`gia-ngan-hang-otp` · nhóm Chiếm tài khoản

- VPBank, [Cảnh giác thủ đoạn giả mạo nhân viên VPBank mời nâng hạn mức thẻ tín dụng!](https://www.vpbank.com.vn/bi-kip-va-chia-se/retail-story-and-tips/goc-canh-giac/canh-giac-thu-doan-gia-mao-nhan-vien-vpbank-moi-nang-han-muc-the-tin-dung), 07/12/2022
- Chương trình Cảnh giác 24/7 (VTV) và GPBank (qua Luật sư Việt Nam), [Cảnh giác bẫy vay tiền trên ứng dụng giả mạo](https://lsvn.vn/canh-giac-bay-vay-tien-tren-ung-dung-gia-mao-chua-nhan-duoc-tien-da-mat-hang-trieu-dong-a181632.html), 27/10/2026

**Kiểm chứng:** Ngân hàng không gửi link qua Zalo hay số lạ để đòi số thẻ, OTP, CVV; nâng hạn mức làm tại chi nhánh (VPBank). Gọi tổng đài in sau thẻ để kiểm tra.

**Thử phản ứng:**
- "Tôi sẽ gọi lại tổng đài in sau thẻ để làm." Nếu là lừa đảo: Bắt làm ngay qua link, nói ưu đãi sắp hết.
- "Tôi ra chi nhánh để nâng hạn mức." Nếu là lừa đảo: Nói chỉ làm online qua Zalo.

## Cài app VNeID, "dịch vụ công" giả để cập nhật thông tin
`app-dich-vu-cong-gia` · nhóm Giả danh cơ quan

- Bộ Công an (qua VOH), [Bộ Công an: Cảnh báo ứng dụng VNeID giả mạo chứa mã độc](https://voh.com.vn/xa-hoi/bo-cong-an-canh-bao-ung-dung-vneid-gia-mao-chua-ma-doc-603475.html), 05/07/2025

**Kiểm chứng:** Không làm theo yêu cầu qua điện thoại; cần cập nhật thì đến Công an xã, phường. Chỉ tải VNeID trên CH Play, App Store. Lỡ cài: báo ngân hàng khóa tài khoản và tắt nguồn điện thoại (Bộ Công an).

**Thử phản ứng:**
- "Tôi sẽ ra công an phường để cập nhật trực tiếp." Nếu là lừa đảo: Bắt cài app qua link ngay.
- "Tôi chỉ tải VNeID trên CH Play hoặc App Store." Nếu là lừa đảo: Gửi file cài đặt hoặc link lạ.

## Trúng thưởng, phải đóng phí để nhận quà
`trung-thuong-phi-nhan-qua` · nhóm Chiếm tài khoản

- Công an TP Hà Nội (qua VietnamPlus), [Hà Nội: Cảnh báo lừa đảo thông qua tặng quà tri ân khách hàng dịp lễ 20/10](https://www.vietnamplus.vn/ha-noi-canh-bao-lua-dao-thong-qua-tang-qua-tri-an-khach-hang-dip-le-20-10-post979679.vnp), 27/09/2024

**Kiểm chứng:** Thận trọng với tin báo trúng thưởng, quà tri ân miễn phí; hỏi lại tổng đài chính thức của doanh nghiệp được nêu tên; có dấu hiệu lừa thì trình báo công an (Công an TP Hà Nội).

**Thử phản ứng:**
- "Tôi sẽ gọi tổng đài chính thức của công ty để xác nhận." Nếu là lừa đảo: Giục, nói chương trình sắp hết hạn.
- "Phí nhận quà trừ vào giá trị giải thưởng giúp tôi." Nếu là lừa đảo: Bắt chuyển tiền trước.

## Học bổng, du học giả đòi phí hồ sơ
`hoc-bong-gia` · nhóm Việc làm

- Phòng Cảnh sát hình sự, Công an TP.HCM (qua Nhà Đầu tư, theo Tuổi Trẻ), [Công an TP.HCM cảnh báo chiêu lừa 'học bổng du học' chiếm đoạt hàng tỷ đồng](https://nhadautu.vn/cong-an-tphcm-canh-bao-chieu-lua-hoc-bong-du-hoc-chiem-doat-hang-ty-dong-d100432.html), 03/11/2025

**Kiểm chứng:** Không chuyển tiền "đóng học bổng", "phí du học" khi chưa xác minh qua nhà trường hoặc cơ quan có thẩm quyền; tự kiểm tra trên website chính thức của trường, đại sứ quán, Bộ GD&ĐT (Công an TP.HCM).

**Thử phản ứng:**
- "Em sẽ xác minh với phòng công tác sinh viên của trường trước." Nếu là lừa đảo: Bảo không cần, giục đóng phí trong ngày.
- "Cho em link thông báo trên website chính thức của trường." Nếu là lừa đảo: Không có, chỉ gửi ảnh hoặc văn bản.

## Cho thuê trọ giả, đòi cọc trước khi xem phòng
`thue-tro-coc-gia` · nhóm Mua bán

- Công an TP.HCM (qua VOH), [Công an TPHCM cảnh báo chiêu lừa thuê trọ nhắm vào sinh viên mùa nhập học](https://voh.com.vn/phap-luat/cong-an-tphcm-canh-bao-chieu-lua-thue-tro-nham-vao-sinh-vien-mua-nhap-hoc-615671.html), 07/09/2025

**Kiểm chứng:** Không chuyển cọc khi chưa đến tận nơi và gặp trực tiếp chủ nhà; xem giấy tờ quyền sở hữu hoặc quyền cho thuê. Giá quá rẻ kèm giục cọc gấp là dấu hiệu lừa (Công an TP.HCM).

**Thử phản ứng:**
- "Mình đến xem phòng, gặp chủ nhà rồi mới cọc nhé." Nếu là lừa đảo: Nói ở xa, nhiều người hỏi, phải cọc ngay.
- "Cho mình xem giấy tờ nhà hoặc hợp đồng thuê gốc." Nếu là lừa đảo: Không có, né tránh.

## "Dịch vụ lấy lại tiền bị lừa": lừa lần hai
`lay-lai-tien-bi-lua` · nhóm Chiếm tài khoản

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo dịch vụ lấy lại tiền khi đã bị lừa](https://special.nhandan.vn/Lua_dao_dich_vu_lay_lai_tien_khi_da_bi_lua/index.html), không ghi ngày

**Kiểm chứng:** Không chuyển tiền cho yêu cầu đột xuất, không rõ ràng; xác minh người gọi qua kênh tin cậy khác. Chỉ làm việc với ngân hàng của bạn và công an nơi cư trú (Cục An toàn thông tin).

**Thử phản ứng:**
- "Lấy lại được tiền rồi tôi mới trả phí." Nếu là lừa đảo: Bắt đóng phí trước.
- "Tôi sẽ trình báo với công an nơi cư trú." Nếu là lừa đảo: Bảo không cần, nói họ "chính là công an".

## Chuyển nhầm tiền rồi đòi trả kèm lãi
`nhan-tien-nham` · nhóm Vay tiền

- Phòng CSHS Công an TP Hà Nội (qua VOV), [Cố tình chuyển tiền nhầm - Thủ đoạn tinh vi nhằm lừa đảo, ép vay nặng lãi](https://vov.vn/phap-luat/co-tinh-chuyen-tien-nham-thu-doan-tinh-vi-nham-lua-dao-ep-vay-nang-lai-872076.vov), 08/07/2021

**Kiểm chứng:** Không tự chuyển trả cho người lạ hay vào tài khoản khác; chờ ngân hàng giải quyết và đến ngân hàng để xác minh. Không đưa OTP cho ai (Công an TP Hà Nội, qua VOV).

**Thử phản ứng:**
- "Bạn liên hệ ngân hàng làm tra soát, ngân hàng sẽ hoàn lại giúp." Nếu là lừa đảo: Nhất quyết đòi chuyển vào số khác, giục gấp.

## Giả nhân viên điện lực dọa cắt điện
`gia-nhan-vien-dien-nuoc-thue` · nhóm Giả danh cơ quan

- EVNHANOI (qua Tuổi Trẻ), [Cảnh báo cuộc gọi giả mạo nhân viên điện lực dọa cắt điện](https://tuoitre.vn/canh-bao-cuoc-goi-gia-mao-nhan-vien-dien-luc-doa-cat-dien-20250718115809762.htm), 18/07/2025

**Kiểm chứng:** Gọi tổng đài chăm sóc khách hàng của điện lực (in trên hóa đơn) để kiểm tra. EVNHANOI không dùng điện thoại cá nhân và không yêu cầu chuyển tiền vào tài khoản cá nhân.

**Thử phản ứng:**
- "Tôi sẽ gọi tổng đài điện lực in trên hóa đơn để kiểm tra." Nếu là lừa đảo: Dọa cắt điện ngay, bắt chuyển khoản.
- "Tôi chỉ thanh toán qua app ngân hàng hoặc ví điện tử." Nếu là lừa đảo: Bắt chuyển vào tài khoản cá nhân hoặc cài phần mềm.

## Dọa "khóa SIM" vì chưa chuẩn hóa thuê bao
`khoa-sim-chuan-hoa` · nhóm Chiếm tài khoản

- Cục An toàn thông tin (24 hình thức lừa đảo trực tuyến), qua Báo Nhân Dân, [Lừa đảo "khóa SIM" vì chưa chuẩn hóa thuê bao](https://special.nhandan.vn/lua-dao-khoa-SIM-vi-chua-chuan-hoa-thue-bao/index.html), không ghi ngày

**Kiểm chứng:** Chỉ làm theo thông báo từ kênh chính thức của nhà mạng; gọi tổng đài nhà mạng hoặc đến điểm giao dịch để chuẩn hóa, không bấm cú pháp theo người lạ (Cục An toàn thông tin).

**Thử phản ứng:**
- "Tôi sẽ ra cửa hàng nhà mạng để chuẩn hóa trực tiếp." Nếu là lừa đảo: Bắt bấm cú pháp ngay, dọa khóa số.
