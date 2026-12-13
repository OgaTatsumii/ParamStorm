# Scan Settings

Mở bằng nút **Settings** trên toolbar.

| Trường | Ý nghĩa |
|---|---|
| **Maximum concurrent requests** | Số request bay cùng lúc (kích thước thread pool). |
| **Unlimited (no rate limit)** | Tick vào = bắn hết sức theo số luồng. |
| **Rate limit (requests / second)** | Trần tốc độ cho cả phiên; preset nhanh 10/15/20/30/50, hoặc gõ số tuỳ ý. |
| **Assumed response time (ms)** | Chỉ dùng để ước lượng tốc độ. |
| **Estimated throughput** | Ước lượng = min(rate limit, threads × 1000 ÷ response time). |

## Cơ chế giới hạn
Một bộ điều nhịp toàn cục cho mỗi request xuất phát cách nhau `1000 / rate` ms, nên dù nhiều
luồng thì tốc độ vẫn ~ đúng số req/s đã chọn. Khi **Unlimited**, tốc độ thật bị chặn bởi
threads ÷ độ trễ phản hồi.

## Tốc độ thực
Khi đang chạy, nhãn `N req/s` cạnh thanh progress hiển thị tốc độ **đo được** để bạn đối
chiếu với ước lượng.

## Mẹo
- Mục tiêu giống production → đặt rate limit (vd 10–20 req/s) cho nhẹ nhàng.
- Lab / crAPI → Unlimited với 15–30 threads thường ổn.
- Endpoint OTP hay có khoá/giới hạn; hạ rate cho phù hợp.
