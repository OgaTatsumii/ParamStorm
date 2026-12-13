# Bắt đầu

## Yêu cầu
- Burp Suite (Community hoặc Professional).
- File `paramstorm.jar` từ [release mới nhất](https://github.com/OgaTatsumii/ParamStorm/releases/latest),
  hoặc tự build (xem [VI-Building-from-Source](VI-Building-from-Source)).

## Cài đặt
1. **Extensions → Installed → Add**.
2. Extension type: **Java** → chọn `paramstorm.jar`.
3. Tab **ParamStorm** hiện trên thanh menu.

## Lần scan đầu
1. Trong **Proxy → HTTP history** (hoặc Logger), chọn một hoặc nhiều request
   (giữ Ctrl/Shift để chọn nhiều).
2. Chuột phải → **Send to ParamStorm (N)**.
3. Mở tab **ParamStorm**. Mỗi request là một card có checkbox ở sidebar trái.
4. (Tuỳ chọn) mở **Settings** để đặt threads / giới hạn tốc độ.
5. Bấm **Start Fuzz**.

## Đọc kết quả
- Mỗi dòng = một payload bắn vào một tham số.
- Cột **Flag**: `HIT` (khác baseline), `OUTLIER` (con lạc loài trong các response của
  tham số đó), hoặc để trống.
- Bấm một dòng để xem đúng request/response ở editor bên dưới.
- Lọc bằng chip **Request**, lớp **Status**, dropdown **Preset**, ô tìm payload, hoặc nút
  **Only HIT / OUTLIER**. Bấm tiêu đề cột để sắp xếp.

## Dùng đúng cách
- Chỉ test mục tiêu được phép. Để luyện tập, chạy **OWASP crAPI** local (Docker).
- Với mục tiêu giống production, đặt **giới hạn tốc độ** để không "dập" server.
