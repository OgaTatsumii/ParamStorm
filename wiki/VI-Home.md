# ParamStorm Wiki (Tiếng Việt)

ParamStorm là một Burp Suite extension (Montoya API) giúp fuzz mọi tham số của một hoặc
nhiều request bằng các payload ký tự đặc biệt, rồi tự đánh dấu những response đáng chú ý.

🇬🇧 English: xem **[Home](Home)**.

## Các trang

- **[VI-Getting-Started](VI-Getting-Started)** — cài đặt, nạp, lần scan đầu
- **[VI-Payloads](VI-Payloads)** — nhóm payload, danh sách tự thêm, test OTP/PIN, import
- **[VI-Scan-Settings](VI-Scan-Settings)** — threads, giới hạn req/s, ước lượng tốc độ
- **[VI-Markers-and-Selection](VI-Markers-and-Selection)** — fuzz theo §vị trí§ kiểu Intruder
- **[VI-Building-from-Source](VI-Building-from-Source)** — Gradle, CI, ghi chú AF_UNIX trên Windows

## Tool làm gì

- Fuzz nhiều request cùng lúc từ menu chuột phải.
- Tự bóc param ở query, form-urlencoded, multipart, JSON body; tự mã hoá an toàn theo
  từng vị trí (URL-encode / JSON-escape) để payload không phá cấu trúc request.
- Phát hiện bất thường bằng baseline-diff **+** outlier (HIT / OUTLIER / ERROR).
- 24+ nhóm payload sửa được, giới hạn tốc độ, bảng kết quả sort/lọc.

> ⚖️ **Chỉ dùng hợp pháp** — mục tiêu được phép, lab (OWASP crAPI), hoặc engagement có uỷ quyền.
