# Markers & Selection

Ngoài param tự bóc, bạn có thể fuzz **đúng một đoạn** của request — giống marker `§...§`
của Burp Intruder. Payload chèn vào là **raw** (không mã hoá), bạn toàn quyền kiểm soát.

## Từ editor của Burp (Proxy / Repeater)
1. Bôi đen một đoạn trong request.
2. Chuột phải → **Send to ParamStorm (fuzz selection)**.
3. Trong ParamStorm nó hiện là request `[sel]`; **Start Fuzz** chỉ fuzz đúng đoạn đó.

## Ngay trong tab ParamStorm (nhiều vị trí)
1. Chọn một request ở sidebar — request gốc nạp vào editor.
2. Bôi đen một đoạn → **Add §** (bọc `§...§`). Lặp lại để đánh nhiều vị trí.
3. **Fuzz § positions** fuzz từng vị trí kiểu **sniper** (mỗi lần thay 1 vị trí, các vị trí
   khác giữ nguyên giá trị gốc).
4. **Clear §** xoá hết marker.

## Lưu ý
- Bôi đen ở tab **Raw** của editor; tab Pretty có thể lệch offset.
- Mỗi vị trí × payload tool làm REPLACE / APPEND, kèm một REMOVE cho mỗi vị trí.
- Payload selection **không** được URL/JSON-encode — dùng kèm payload raw khi cần.
